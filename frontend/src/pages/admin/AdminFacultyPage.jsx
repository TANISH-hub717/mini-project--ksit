import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../services/api';
import ConfirmationDialog from '../../components/ConfirmationDialog';
import FormFieldLabel from '../../components/FormFieldLabel';
import { formatDate } from '../../utils/dateFormat';
import {
  Users,
  Trash2,
  Search,
  AlertCircle,
  CheckCircle2,
  Mail,
  Phone,
  Building2,
  BadgeCheck,
  UserCheck,
  XCircle,
  X,
  ArrowRightLeft
} from 'lucide-react';

export default function AdminFacultyPage() {
  const [faculty, setFaculty] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL'); // 'ALL' | 'PENDING_APPROVAL' | 'APPROVED' | 'REJECTED'
  const [facultyToDelete, setFacultyToDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [processingId, setProcessingId] = useState(null);

  // Decline modal
  const [facultyToReject, setFacultyToReject] = useState(null);
  const [rejectReason, setRejectReason] = useState('');

  useEffect(() => {
    if (!facultyToReject) return;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !processingId) setFacultyToReject(null);
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [facultyToReject, processingId]);

  const loadFaculty = useCallback(async (query = '') => {
    setError('');
    try {
      const res = await api.getFacultyList(query);
      if (res.success && res.data) {
        setFaculty(res.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to load faculty directory.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadFaculty();
  }, [loadFaculty]);

  const handleApproveFaculty = async (member) => {
    if (processingId) return;
    setProcessingId(member.id);
    setError('');
    setSuccess('');
    try {
      const res = await api.approveFacultyMember(member.id);
      if (res.success && res.data) {
        setFaculty((prev) => prev.map((f) => (f.id === member.id ? res.data : f)));
        setSuccess(`Approved "${member.fullName}". Notification and email confirmation with sign-in link sent to ${member.email}.`);
      }
    } catch (err) {
      setError(err.message || 'Failed to approve faculty registration.');
    } finally {
      setProcessingId(null);
    }
  };

  const handleConfirmReject = async () => {
    if (!facultyToReject || processingId) return;
    const target = facultyToReject;
    setProcessingId(target.id);
    setError('');
    setSuccess('');
    try {
      const res = await api.rejectFacultyMember(target.id, rejectReason.trim());
      if (res.success && res.data) {
        setFaculty((prev) => prev.map((f) => (f.id === target.id ? res.data : f)));
        setSuccess(`Declined registration for "${target.fullName}". Notification and email sent to ${target.email}.`);
        setFacultyToReject(null);
        setRejectReason('');
      }
    } catch (err) {
      setError(err.message || 'Failed to decline faculty registration.');
      setFacultyToReject(null);
    } finally {
      setProcessingId(null);
    }
  };

  const handleConfirmDelete = async () => {
    if (!facultyToDelete || deleting) return;
    setDeleting(true);
    setError('');
    setSuccess('');
    try {
      const res = await api.deleteFacultyMember(facultyToDelete.id);
      if (res.success) {
        setSuccess(`Faculty member "${facultyToDelete.fullName}" has been deleted. Any pending or approved bookings were cancelled while historical audit records remain preserved.`);
        setFaculty((prev) => prev.filter((f) => f.id !== facultyToDelete.id));
        setFacultyToDelete(null);
      }
    } catch (err) {
      setError(err.message || 'Failed to delete faculty member.');
      setFacultyToDelete(null);
    } finally {
      setDeleting(false);
    }
  };

  const pendingCount = faculty.filter(
    (f) => (f.approvalStatus || 'APPROVED') === 'PENDING_APPROVAL' && f.profileCompleted !== false
  ).length;

  const filteredFaculty = faculty
    .filter((f) => {
      const status = f.approvalStatus || 'APPROVED';
      if (statusFilter === 'PENDING_APPROVAL') {
        if (status !== 'PENDING_APPROVAL' || f.profileCompleted === false) return false;
      } else if (statusFilter !== 'ALL' && status !== statusFilter) {
        return false;
      }
      const q = searchQuery.trim().toLowerCase();
      if (!q) return true;
      return (
        (f.fullName || '').toLowerCase().includes(q) ||
        (f.email || '').toLowerCase().includes(q) ||
        (f.staffId || '').toLowerCase().includes(q) ||
        (f.department || '').toLowerCase().includes(q) ||
        (f.designation || '').toLowerCase().includes(q)
      );
    })
    .sort((a, b) => {
      const aPending = (a.approvalStatus || 'APPROVED') === 'PENDING_APPROVAL' ? 0 : 1;
      const bPending = (b.approvalStatus || 'APPROVED') === 'PENDING_APPROVAL' ? 0 : 1;
      return aPending - bPending;
    });

  const renderStatusBadge = (member) => {
    if (member.profileCompleted === false && (member.approvalStatus || 'PENDING_APPROVAL') !== 'REJECTED') {
      return (
        <span
          className="status-badge"
          style={{ backgroundColor: '#f1f5f9', color: '#475569', border: '1px solid #cbd5e1' }}
        >
          Onboarding Incomplete
        </span>
      );
    }
    const approval = member.approvalStatus || 'APPROVED';
    if (approval === 'PENDING_APPROVAL') {
      return (
        <span
          className="status-badge"
          style={{ backgroundColor: '#FEF3C7', color: '#92400E', border: '1px solid #FDE68A' }}
        >
          Pending Approval
        </span>
      );
    }
    if (approval === 'REJECTED') {
      return (
        <span
          className="status-badge"
          style={{ backgroundColor: 'var(--color-status-error-bg)', color: 'var(--color-status-error-text)', border: '1px solid var(--color-status-error-border)' }}
        >
          Declined
        </span>
      );
    }
    const isActive = member.isActive ?? member.active ?? true;
    return (
      <span className={`status-badge ${isActive ? 'confirmed' : 'cancelled'}`}>
        {isActive ? 'Active' : 'Inactive'}
      </span>
    );
  };

  return (
    <div className="admin-venues-page">
      <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '1rem' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
            <span className="role-tag admin" style={{ background: '#fee2e2', color: 'var(--color-ksit-maroon)', border: '1px solid #fca5a5', fontWeight: 700 }}>
              KSIT FACULTY DIRECTORY
            </span>
            <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
          </div>
          <h1 className="page-title">Faculty &amp; Staff Accounts</h1>
          <p className="page-subtitle">Approve first-time faculty registrations, inspect booking counts, or manage faculty accounts.</p>
        </div>
        <div className="admin-header-actions">
          <Link to="/profile#transfer-admin" className="btn btn-secondary">
            <ArrowRightLeft size={16} />
            <span>Transfer Admin Role</span>
          </Link>
        </div>
      </div>

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1.25rem' }}>
          <CheckCircle2 size={18} />
          <span>{success}</span>
        </div>
      )}

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      <div className="bookings-tabs-bar" style={{ marginBottom: '1rem' }}>
        <button
          type="button"
          className={`tab-btn ${statusFilter === 'ALL' ? 'active' : ''}`}
          onClick={() => setStatusFilter('ALL')}
        >
          All Faculty ({faculty.length})
        </button>
        <button
          type="button"
          className={`tab-btn ${statusFilter === 'PENDING_APPROVAL' ? 'active' : ''}`}
          onClick={() => setStatusFilter('PENDING_APPROVAL')}
        >
          Pending Approval ({pendingCount})
        </button>
        <button
          type="button"
          className={`tab-btn ${statusFilter === 'APPROVED' ? 'active' : ''}`}
          onClick={() => setStatusFilter('APPROVED')}
        >
          Approved ({faculty.filter((f) => (f.approvalStatus || 'APPROVED') === 'APPROVED').length})
        </button>
      </div>

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.25rem', gap: '1rem', flexWrap: 'wrap' }}>
        <span style={{ fontSize: '0.875rem', color: 'var(--color-text-secondary)' }}>
          Showing <strong>{filteredFaculty.length}</strong> faculty {filteredFaculty.length === 1 ? 'member' : 'members'}
        </span>

        <div style={{ position: 'relative', width: '320px', maxWidth: '100%' }}>
          <Search size={16} style={{ position: 'absolute', left: '0.75rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--color-text-muted)' }} />
          <input
            type="text"
            className="form-control"
            placeholder="Search by name, dept..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            style={{ paddingLeft: '2.25rem', width: '100%' }}
          />
        </div>
      </div>

      {loading ? (
        <div className="empty-state">
          <p>Loading faculty directory...</p>
        </div>
      ) : filteredFaculty.length === 0 ? (
        <div className="empty-state">
          <Users size={44} className="empty-state-icon" />
          <h3 className="empty-state-title">No Faculty Members Found</h3>
          <p className="empty-state-desc">No registered faculty accounts matched your search criteria.</p>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="data-table">
            <thead>
              <tr>
                <th>Faculty Member</th>
                <th>Department &amp; Designation</th>
                <th>Contact</th>
                <th>Bookings</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredFaculty.map((member) => {
                const approval = member.approvalStatus || 'APPROVED';
                const isPending = approval === 'PENDING_APPROVAL' && member.profileCompleted !== false;
                const canApprove = (isPending || approval === 'REJECTED') && member.profileCompleted !== false;
                return (
                  <tr key={member.id} style={isPending ? { backgroundColor: '#fffbeb' } : undefined}>
                    <td>
                      <div style={{ fontWeight: 700, color: 'var(--color-text-main)' }}>{member.fullName}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--color-text-muted)', display: 'flex', alignItems: 'center', gap: '0.3rem', marginTop: '0.15rem' }}>
                        <BadgeCheck size={12} />
                        <span>{member.staffId || 'No Staff ID'}</span>
                        {member.createdAt && <span>• Joined {formatDate(member.createdAt)}</span>}
                      </div>
                    </td>
                    <td>
                      <div style={{ fontSize: '0.85rem', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                        <Building2 size={13} style={{ color: 'var(--color-primary)' }} />
                        <span>{member.department || 'Academic Department'}</span>
                      </div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--color-text-secondary)', marginTop: '0.15rem' }}>
                        {member.designation || 'Faculty'}
                      </div>
                    </td>
                    <td>
                      <div style={{ fontSize: '0.82rem', display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                        <Mail size={13} style={{ color: 'var(--color-text-muted)' }} />
                        <span>{member.email}</span>
                      </div>
                      {member.phone && (
                        <div style={{ fontSize: '0.78rem', color: 'var(--color-text-muted)', display: 'flex', alignItems: 'center', gap: '0.35rem', marginTop: '0.15rem' }}>
                          <Phone size={12} />
                          <span>{member.phone}</span>
                        </div>
                      )}
                    </td>
                    <td>
                      <span className="status-badge confirmed">{member.totalBookings ?? 0} total</span>
                    </td>
                    <td>{renderStatusBadge(member)}</td>
                    <td style={{ textAlign: 'right' }}>
                      <div style={{ display: 'inline-flex', gap: '0.45rem', flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                        {canApprove && (
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            onClick={() => handleApproveFaculty(member)}
                            disabled={processingId === member.id}
                            title={`Approve ${member.fullName}`}
                          >
                            <UserCheck size={14} />
                            <span>{processingId === member.id ? 'Approving...' : 'Approve'}</span>
                          </button>
                        )}
                        {isPending && (
                          <button
                            type="button"
                            className="btn btn-outline-danger btn-sm"
                            onClick={() => {
                              setFacultyToReject(member);
                              setRejectReason('');
                            }}
                            disabled={processingId === member.id}
                            title={`Decline ${member.fullName}`}
                          >
                            <XCircle size={14} />
                            <span>Decline</span>
                          </button>
                        )}
                        <button
                          type="button"
                          className="btn btn-outline-danger btn-sm"
                          onClick={() => setFacultyToDelete(member)}
                          title={`Delete ${member.fullName}`}
                          aria-label={`Delete ${member.fullName}`}
                        >
                          <Trash2 size={14} />
                          <span>Delete</span>
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Decline Modal */}
      {facultyToReject && (
        <div className="modal-overlay" onClick={() => !processingId && setFacultyToReject(null)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '460px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <XCircle size={18} style={{ color: 'var(--color-accent-terracotta)' }} />
                <h3 className="modal-title">Decline Faculty Registration</h3>
              </div>
              <button type="button" className="btn-close" onClick={() => setFacultyToReject(null)} disabled={Boolean(processingId)}>
                <X size={18} />
              </button>
            </div>
            <div className="modal-body">
              <p style={{ fontSize: '0.9rem', color: 'var(--color-text-secondary)', marginBottom: '0.75rem' }}>
                Decline registration for <strong>{facultyToReject.fullName}</strong> ({facultyToReject.email})? They will be notified by email.
              </p>
              <div className="form-group">
                <FormFieldLabel optional>Reason for Declining</FormFieldLabel>
                <textarea
                  className="form-control"
                  rows={3}
                  placeholder="eg : Unable to recognize you"
                  value={rejectReason}
                  onChange={(e) => setRejectReason(e.target.value)}
                />
              </div>
            </div>
            <div className="modal-footer">
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setFacultyToReject(null)} disabled={Boolean(processingId)}>
                Cancel
              </button>
              <button type="button" className="btn btn-danger btn-sm" onClick={handleConfirmReject} disabled={Boolean(processingId)}>
                {processingId ? 'Declining...' : 'Confirm Decline'}
              </button>
            </div>
          </div>
        </div>
      )}

      <ConfirmationDialog
        isOpen={Boolean(facultyToDelete)}
        title="Delete Faculty Member"
        message={`Are you sure you want to delete "${facultyToDelete?.fullName}" (${facultyToDelete?.email})? This will immediately revoke their access and cancel any pending or approved bookings, while preserving historical audit records.`}
        confirmText="Delete Faculty"
        cancelText="Cancel"
        isDanger={true}
        loading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setFacultyToDelete(null)}
      />
    </div>
  );
}
