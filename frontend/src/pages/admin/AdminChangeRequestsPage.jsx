import React, { useEffect, useState, useCallback } from 'react';
import { api } from '../../services/api';
import ConfirmationDialog from '../../components/ConfirmationDialog';
import EventTimelineModal from '../../components/EventTimelineModal';
import FormFieldLabel from '../../components/FormFieldLabel';
import { formatDate, formatDateTime, formatTime12 } from '../../utils/dateFormat';
import {
  GitPullRequest, ArrowRight, CheckCircle2, XCircle, History,
  AlertCircle, Calendar, Clock, Building2, Users, RefreshCw
} from 'lucide-react';

export default function AdminChangeRequestsPage() {
  const [requests, setRequests] = useState([]);
  const [statusFilter, setStatusFilter] = useState('PENDING');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionMsg, setActionMsg] = useState('');

  // Approve confirmation
  const [approveTarget, setApproveTarget] = useState(null);
  const [processing, setProcessing] = useState(false);

  // Reject modal + confirmation
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectRemarks, setRejectRemarks] = useState('');
  const [confirmRejectOpen, setConfirmRejectOpen] = useState(false);

  // Timeline modal
  const [timelineBooking, setTimelineBooking] = useState(null);

  useEffect(() => {
    if (!rejectTarget) return;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !confirmRejectOpen && !processing) {
        setRejectTarget(null);
      }
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [rejectTarget, confirmRejectOpen, processing]);

  const loadRequests = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const res = await api.getAdminChangeRequests(statusFilter === 'ALL' ? null : statusFilter);
      setRequests(res.data || []);
    } catch (err) {
      setError(err.message || 'Failed to load event change requests.');
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadRequests();
  }, [loadRequests]);

  const handleConfirmApprove = async () => {
    if (!approveTarget) return;
    const req = approveTarget;
    setApproveTarget(null);
    setError('');
    setActionMsg('');
    try {
      setProcessing(true);
      await api.reviewChangeRequest(req.id, 'APPROVED', 'Approved by Administrator');
      setActionMsg(`${req.requestType.replaceAll('_', ' ')} for "${req.eventTitle}" approved successfully.`);
      await loadRequests();
    } catch (err) {
      setError(err.message || 'Failed to approve change request.');
    } finally {
      setProcessing(false);
    }
  };

  const handleConfirmReject = async () => {
    if (!rejectTarget) return;
    setConfirmRejectOpen(false);
    setError('');
    setActionMsg('');
    try {
      setProcessing(true);
      await api.reviewChangeRequest(rejectTarget.id, 'REJECTED', rejectRemarks.trim());
      setActionMsg(`Change request for "${rejectTarget.eventTitle}" rejected. Original booking preserved.`);
      setRejectTarget(null);
      setRejectRemarks('');
      await loadRequests();
    } catch (err) {
      setError(err.message || 'Failed to reject change request.');
    } finally {
      setProcessing(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Event Change Requests</h1>
          <p className="page-subtitle">
            Review postponement, venue change, rescheduling, and cancellation requests with side-by-side comparison.
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={loadRequests} disabled={loading}>
          <RefreshCw size={15} /> Refresh
        </button>
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}
      {actionMsg && (
        <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
          <CheckCircle2 size={18} />
          <span>{actionMsg}</span>
        </div>
      )}

      <div className="bookings-tabs-bar" style={{ marginBottom: '1.25rem' }}>
        {['PENDING', 'APPROVED', 'REJECTED', 'ALL'].map((st) => (
          <button
            key={st}
            type="button"
            className={`tab-btn ${statusFilter === st ? 'active' : ''}`}
            onClick={() => setStatusFilter(st)}
          >
            {st === 'ALL' ? 'All Requests' : st.charAt(0) + st.slice(1).toLowerCase()}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="loading-state">Loading event change requests...</div>
      ) : requests.length === 0 ? (
        <div className="empty-state">
          <GitPullRequest size={36} style={{ opacity: 0.4, marginBottom: '0.5rem' }} />
          <div>No {statusFilter === 'ALL' ? '' : statusFilter.toLowerCase()} event change requests found.</div>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '1.1rem' }}>
          {requests.map((cr) => (
            <div key={cr.id} className="dashboard-panel" style={{ padding: '1.25rem 1.5rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '1rem', flexWrap: 'wrap', marginBottom: '0.9rem' }}>
                <div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                    <span className="status-badge status-pending">{cr.requestType.replaceAll('_', ' ')}</span>
                    <span className={`status-badge status-${cr.status.toLowerCase()}`}>{cr.status}</span>
                    <span style={{ fontSize: '0.8rem', color: 'var(--color-text-muted)' }}>
                      {cr.bookingReference} &bull; Submitted {formatDateTime(cr.createdAt)}
                    </span>
                  </div>
                  <h3 style={{ marginTop: '0.4rem', fontSize: '1.1rem', color: 'var(--color-ksit-navy)' }}>
                    {cr.eventTitle}
                  </h3>
                  <div style={{ fontSize: '0.84rem', color: 'var(--color-text-secondary)' }}>
                    Organiser: <strong>{cr.requestedByName}</strong> ({cr.departmentName || 'Department'})
                  </div>
                </div>

                {cr.status === 'PENDING' && cr.requestType !== 'CANCELLATION' && (
                  <span className={`status-badge ${cr.proposedSlotAvailable ? 'status-approved' : 'status-rejected'}`}>
                    {cr.proposedSlotAvailable ? 'Proposed Slot Available' : cr.availabilityMessage || 'Slot Conflict'}
                  </span>
                )}
              </div>

              {/* CURRENT vs PROPOSED Comparison */}
              <div className="comparison-grid">
                <div className="comparison-box current">
                  <div className="comparison-box-title">CURRENT BOOKING</div>
                  <div className="comparison-row"><Building2 size={14} /> {cr.currentVenueName}</div>
                  <div className="comparison-row"><Calendar size={14} /> {formatDate(cr.currentEventDate)}</div>
                  <div className="comparison-row"><Clock size={14} /> {cr.currentWholeDay ? 'Whole Day' : `${formatTime12(cr.currentStartTime)} – ${formatTime12(cr.currentEndTime)}`}</div>
                  <div className="comparison-row"><Users size={14} /> {cr.currentAttendees} attendees</div>
                </div>

                <div className="comparison-arrow-wrap">
                  <ArrowRight size={20} />
                </div>

                <div className="comparison-box proposed">
                  <div className="comparison-box-title">
                    {cr.requestType === 'CANCELLATION' ? 'REQUESTED ACTION' : 'PROPOSED BOOKING'}
                  </div>
                  {cr.requestType === 'CANCELLATION' ? (
                    <div style={{ color: '#991b1b', fontWeight: 600, fontSize: '0.9rem', padding: '0.5rem 0' }}>
                      Cancel Confirmed Event &amp; Release Venue Slot
                    </div>
                  ) : (
                    <>
                      <div className="comparison-row"><Building2 size={14} /> {cr.proposedVenueName}</div>
                      <div className="comparison-row"><Calendar size={14} /> {formatDate(cr.proposedEventDate)}</div>
                      <div className="comparison-row"><Clock size={14} /> {cr.proposedWholeDay ? 'Whole Day' : `${formatTime12(cr.proposedStartTime)} – ${formatTime12(cr.proposedEndTime)}`}</div>
                      <div className="comparison-row"><Users size={14} /> {cr.proposedAttendees} attendees</div>
                    </>
                  )}
                </div>
              </div>

              <div style={{ marginTop: '0.85rem', fontSize: '0.875rem', color: 'var(--color-text-main)' }}>
                <strong>Reason:</strong> {cr.reason}
                {cr.remarks && <span style={{ color: 'var(--color-text-muted)' }}> &bull; Remarks: {cr.remarks}</span>}
              </div>

              {cr.reviewRemarks && cr.status !== 'PENDING' && (
                <div style={{ marginTop: '0.45rem', fontSize: '0.84rem', color: cr.status === 'REJECTED' ? '#991b1b' : '#065f46' }}>
                  <strong>Admin Decision ({cr.reviewedByName}):</strong> {cr.reviewRemarks}
                </div>
              )}

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem', marginTop: '1rem', flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setTimelineBooking({ id: cr.bookingId, title: cr.eventTitle, bookingReference: cr.bookingReference })}
                >
                  <History size={14} /> View History
                </button>
                {cr.status === 'PENDING' && (
                  <>
                    <button
                      type="button"
                      className="btn btn-outline-danger btn-sm"
                      disabled={processing}
                      onClick={() => { setRejectTarget(cr); setRejectRemarks(''); }}
                    >
                      <XCircle size={14} /> Reject
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={processing || (cr.requestType !== 'CANCELLATION' && cr.proposedSlotAvailable === false)}
                      onClick={() => setApproveTarget(cr)}
                    >
                      <CheckCircle2 size={14} /> Approve Request
                    </button>
                  </>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Approve Confirmation Dialog */}
      <ConfirmationDialog
        isOpen={Boolean(approveTarget)}
        title="Confirm Change Request Approval"
        message={approveTarget ? `Approve ${approveTarget.requestType.replaceAll('_', ' ')} for "${approveTarget.eventTitle}"? Availability will be revalidated atomically.` : ''}
        confirmText="Approve Request"
        loading={processing}
        onConfirm={handleConfirmApprove}
        onCancel={() => setApproveTarget(null)}
      />

      {/* Reject Reason Modal */}
      {rejectTarget && (
        <div className="modal-overlay" onClick={() => setRejectTarget(null)}>
          <div className="modal-dialog" style={{ maxWidth: '480px' }} onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h3 className="modal-title">Reject Change Request</h3>
              <button type="button" className="btn-close" onClick={() => setRejectTarget(null)}>&times;</button>
            </div>
            <div className="modal-body">
              <p style={{ fontSize: '0.88rem', color: 'var(--color-text-secondary)', marginBottom: '0.75rem' }}>
                The original confirmed booking for <strong>{rejectTarget.eventTitle}</strong> will remain intact. Please provide a rejection reason for the faculty organiser.
              </p>
              <div className="form-group">
                <FormFieldLabel required>Rejection Reason</FormFieldLabel>
                <textarea
                  className="form-control"
                  rows={3}
                  value={rejectRemarks}
                  onChange={(e) => setRejectRemarks(e.target.value)}
                  placeholder="Explain why this request cannot be approved..."
                />
              </div>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary" onClick={() => setRejectTarget(null)}>Cancel</button>
              <button
                type="button"
                className="btn btn-danger"
                disabled={!rejectRemarks.trim()}
                onClick={() => setConfirmRejectOpen(true)}
              >
                Continue to Reject
              </button>
            </div>
          </div>
        </div>
      )}

      <ConfirmationDialog
        isOpen={confirmRejectOpen}
        title="Confirm Rejection"
        message="Reject this change request and notify the faculty organiser?"
        confirmText="Reject Request"
        isDanger={true}
        loading={processing}
        onConfirm={handleConfirmReject}
        onCancel={() => setConfirmRejectOpen(false)}
      />

      <EventTimelineModal
        isOpen={Boolean(timelineBooking)}
        booking={timelineBooking}
        onClose={() => setTimelineBooking(null)}
      />
    </div>
  );
}
