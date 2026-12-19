import React, { useEffect, useState } from 'react';
import { api } from '../services/api';
import { EventTimelineList } from './EventTimelineModal';
import ConfirmationDialog from './ConfirmationDialog';
import TimeSlotPicker from './TimeSlotPicker';
import UnifiedDatePicker from './UnifiedDatePicker';
import FormFieldLabel from './FormFieldLabel';
import { useFormEnterNavigation } from '../utils/formNavigation';
import { formatBookingSlot } from '../utils/dateFormat';
import {
  X, Edit3, CalendarClock, Building2, XCircle, History,
  CheckCircle2, AlertCircle, ShieldAlert, Send
} from 'lucide-react';

function getTodayIso() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function getTomorrowIso() {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function isCompletedBooking(b) {
  if (!b || b.status !== 'APPROVED') return false;
  const endDt = new Date(`${b.eventDate}T${b.endTime}`);
  return endDt < new Date();
}

export default function EventManagementModal({
  isOpen,
  booking,
  mode = 'faculty', // 'faculty' | 'admin'
  initialTab = 'details',
  onClose,
  onUpdated
}) {
  const [activeTab, setActiveTab] = useState(initialTab);
  const [venues, setVenues] = useState([]);
  const [requests, setRequests] = useState([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Non-resource direct edit state (Faculty)
  const [title, setTitle] = useState('');
  const [purpose, setPurpose] = useState('');
  const [equipment, setEquipment] = useState('');
  const [setup, setSetup] = useState('');
  const [remarks, setRemarks] = useState('');
  const { formRef, handleKeyDown } = useFormEnterNavigation();
  const { formRef: changeFormRef, handleKeyDown: handleChangeKeyDown } = useFormEnterNavigation();
  const { formRef: cancelFormRef, handleKeyDown: handleCancelKeyDown } = useFormEnterNavigation();
  const { formRef: adminFormRef, handleKeyDown: handleAdminKeyDown } = useFormEnterNavigation();

  // Change request state (Faculty)
  const [proposedVenueId, setProposedVenueId] = useState('');
  const [proposedDate, setProposedDate] = useState('');
  const [proposedWholeDay, setProposedWholeDay] = useState(false);
  const [proposedStart, setProposedStart] = useState('');
  const [proposedEnd, setProposedEnd] = useState('');
  const [proposedAttendees, setProposedAttendees] = useState('');
  const [changeReason, setChangeReason] = useState('');
  const [changeRemarks, setChangeRemarks] = useState('');
  const [availability, setAvailability] = useState(null);
  const [checkingAvail, setCheckingAvail] = useState(false);

  // Admin direct management state
  const [adminReason, setAdminReason] = useState('');
  const [confirmSaveOpen, setConfirmSaveOpen] = useState(false);
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !confirmSaveOpen && !confirmCancelOpen && onClose) onClose();
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [isOpen, confirmSaveOpen, confirmCancelOpen, onClose]);

  useEffect(() => {
    if (!isOpen || !booking) return;
    setActiveTab(mode === 'admin' ? (initialTab === 'history' ? 'history' : 'adminManage') : initialTab);
    setError('');
    setSuccess('');
    setAvailability(null);

    setTitle(booking.title || '');
    setPurpose(booking.purpose || '');
    setEquipment(booking.equipmentRequirements || '');
    setSetup(booking.setupRequirements || '');
    setRemarks(booking.additionalRemarks || '');

    const isWholeDay = Boolean(booking.wholeDay);
    setProposedVenueId(String(booking.venueId || ''));
    setProposedDate(booking.eventDate || '');
    setProposedWholeDay(isWholeDay);
    setProposedStart(isWholeDay ? '09:00' : (booking.startTime || '').slice(0, 5));
    setProposedEnd(isWholeDay ? '17:00' : (booking.endTime || '').slice(0, 5));
    setProposedAttendees(String(booking.attendees || ''));
    setChangeReason('');
    setChangeRemarks('');
    setAdminReason('');
    setCancelReason('');

    Promise.all([
      api.getVenues().catch(() => ({ data: [] })),
      api.getBookingChangeRequests(booking.id).catch(() => ({ data: [] }))
    ]).then(([vRes, crRes]) => {
      setVenues(vRes.data || []);
      setRequests(crRes.data || []);
    });
  }, [isOpen, booking, mode, initialTab]);

  if (!isOpen || !booking) return null;

  const isCompleted = isCompletedBooking(booking);
  const isClosed = booking.status === 'CANCELLED' || booking.status === 'REJECTED';
  const canRequestChanges = mode === 'faculty' && booking.status === 'APPROVED' && !isCompleted;
  const canDirectEditFaculty = mode === 'faculty' && !isClosed && !isCompleted;

  const handleCheckAvailability = async () => {
    setError('');
    setAvailability(null);
    if (!proposedVenueId || !proposedDate || (!proposedWholeDay && (!proposedStart || !proposedEnd))) {
      setError(proposedWholeDay
        ? 'Please select venue and date to check availability.'
        : 'Please select venue, date, start time, and end time to check availability.');
      return;
    }
    try {
      setCheckingAvail(true);
      const res = await api.checkAvailability({
        venueId: Number(proposedVenueId),
        eventDate: proposedDate,
        wholeDay: Boolean(proposedWholeDay),
        startTime: proposedWholeDay ? '00:00:00' : (proposedStart.length === 5 ? `${proposedStart}:00` : proposedStart),
        endTime: proposedWholeDay ? '23:59:59' : (proposedEnd.length === 5 ? `${proposedEnd}:00` : proposedEnd),
        excludeBookingId: booking.id
      });
      setAvailability(res.data);
    } catch (err) {
      setError(err.message || 'Failed to check slot availability.');
    } finally {
      setCheckingAvail(false);
    }
  };

  const handleFacultyDirectSave = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      setSubmitting(true);
      const res = await api.updateBookingDetails(booking.id, {
        title,
        purpose,
        equipmentRequirements: equipment,
        setupRequirements: setup,
        additionalRemarks: remarks
      });
      setSuccess('Event details updated successfully.');
      if (onUpdated) onUpdated(res.data);
    } catch (err) {
      setError(err.message || 'Failed to update event details.');
    } finally {
      setSubmitting(false);
    }
  };

  const inferPostponeRequestType = () => {
    const origStart = (booking.startTime || '').slice(0, 5);
    const origEnd = (booking.endTime || '').slice(0, 5);
    const curStart = (proposedStart || '').slice(0, 5);
    const curEnd = (proposedEnd || '').slice(0, 5);
    const sameVenue = Number(proposedVenueId) === Number(booking.venueId);
    const sameDate = proposedDate === booking.eventDate;

    if (sameVenue && sameDate) {
      if (Boolean(proposedWholeDay) !== Boolean(booking.wholeDay) || (!proposedWholeDay && (curStart !== origStart || curEnd !== origEnd))) {
        return 'TIME_CHANGE';
      }
      if (Number(proposedAttendees) !== Number(booking.attendees)) {
        return 'ATTENDANCE_CHANGE';
      }
    }
    return 'POSTPONEMENT';
  };

  const handleSubmitChangeRequest = async (requestType) => {
    setError('');
    setSuccess('');
    if (!changeReason.trim()) {
      setError('Please provide a clear reason for this request.');
      return;
    }
    try {
      setSubmitting(true);
      const payload = {
        requestType,
        reason: changeReason.trim(),
        remarks: changeRemarks.trim() || null
      };
      if (requestType !== 'CANCELLATION') {
        payload.proposedVenueId = Number(proposedVenueId);
        payload.proposedEventDate = proposedDate;
        payload.proposedWholeDay = Boolean(proposedWholeDay);
        payload.proposedStartTime = proposedWholeDay ? '00:00:00' : (proposedStart.length === 5 ? `${proposedStart}:00` : proposedStart);
        payload.proposedEndTime = proposedWholeDay ? '23:59:59' : (proposedEnd.length === 5 ? `${proposedEnd}:00` : proposedEnd);
        payload.proposedAttendees = Number(proposedAttendees);
      }
      await api.submitChangeRequest(booking.id, payload);
      setSuccess('Change request submitted to Administration. Original booking remains active until approved.');
      setChangeReason('');
      setChangeRemarks('');
      const crRes = await api.getBookingChangeRequests(booking.id);
      setRequests(crRes.data || []);
      if (onUpdated) onUpdated();
    } catch (err) {
      setError(err.message || 'Failed to submit change request.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleAdminDirectSave = async () => {
    setConfirmSaveOpen(false);
    setError('');
    setSuccess('');
    try {
      setSubmitting(true);
      const res = await api.adminDirectManageBooking(booking.id, {
        title,
        purpose,
        venueId: Number(proposedVenueId),
        eventDate: proposedDate,
        wholeDay: Boolean(proposedWholeDay),
        startTime: proposedWholeDay ? '00:00:00' : (proposedStart.length === 5 ? `${proposedStart}:00` : proposedStart),
        endTime: proposedWholeDay ? '23:59:59' : (proposedEnd.length === 5 ? `${proposedEnd}:00` : proposedEnd),
        attendees: Number(proposedAttendees),
        equipmentRequirements: equipment,
        setupRequirements: setup,
        additionalRemarks: remarks,
        reason: adminReason.trim()
      });
      setSuccess('Event updated directly and faculty organiser notified.');
      setAdminReason('');
      if (onUpdated) onUpdated(res.data);
    } catch (err) {
      setError(err.message || 'Failed to update event.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleAdminCancelEvent = async () => {
    setConfirmCancelOpen(false);
    setError('');
    setSuccess('');
    try {
      setSubmitting(true);
      const res = await api.adminCancelBooking(booking.id, cancelReason.trim());
      setSuccess('Event cancelled and faculty organiser notified.');
      if (onUpdated) onUpdated(res.data);
    } catch (err) {
      setError(err.message || 'Failed to cancel event.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-dialog" style={{ maxWidth: '780px' }} onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div>
            <h3 className="modal-title" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              {mode === 'admin' ? 'Admin Event Management' : 'Manage Event'}
              <span className={`status-badge status-${booking.status?.toLowerCase()}`}>{booking.status}</span>
            </h3>
            <div style={{ fontSize: '0.82rem', color: 'var(--color-text-muted)', marginTop: '0.2rem' }}>
              {booking.bookingReference} &bull; {booking.venueName} &bull; {formatBookingSlot(booking.eventDate, booking.startTime, booking.endTime, booking.wholeDay)}
            </div>
          </div>
          <button type="button" className="btn-close" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ maxHeight: '75vh', overflowY: 'auto' }}>
          {/* Navigation Tabs */}
          <div className="lifecycle-tabs">
            {mode === 'faculty' && (
              <>
                {canDirectEditFaculty && (
                  <button
                    type="button"
                    className={`lifecycle-tab ${activeTab === 'details' ? 'active' : ''}`}
                    onClick={() => { setActiveTab('details'); setError(''); setSuccess(''); }}
                  >
                    <Edit3 size={14} /> Edit Details
                  </button>
                )}
                {canRequestChanges && (
                  <>
                    <button
                      type="button"
                      className={`lifecycle-tab ${activeTab === 'postpone' ? 'active' : ''}`}
                      onClick={() => { setActiveTab('postpone'); setError(''); setSuccess(''); setAvailability(null); }}
                    >
                      <CalendarClock size={14} /> Postpone / Reschedule
                    </button>
                    <button
                      type="button"
                      className={`lifecycle-tab ${activeTab === 'venue' ? 'active' : ''}`}
                      onClick={() => { setActiveTab('venue'); setError(''); setSuccess(''); setAvailability(null); }}
                    >
                      <Building2 size={14} /> Change Venue
                    </button>
                    <button
                      type="button"
                      className={`lifecycle-tab ${activeTab === 'cancel' ? 'active' : ''}`}
                      onClick={() => { setActiveTab('cancel'); setError(''); setSuccess(''); }}
                    >
                      <XCircle size={14} /> Request Cancellation
                    </button>
                  </>
                )}
                <button
                  type="button"
                  className={`lifecycle-tab ${activeTab === 'history' ? 'active' : ''}`}
                  onClick={() => { setActiveTab('history'); setError(''); setSuccess(''); }}
                >
                  <History size={14} /> Requests &amp; History ({requests.length})
                </button>
              </>
            )}

            {mode === 'admin' && (
              <>
                {!isClosed && (
                  <button
                    type="button"
                    className={`lifecycle-tab ${activeTab === 'adminManage' ? 'active' : ''}`}
                    onClick={() => { setActiveTab('adminManage'); setError(''); setSuccess(''); }}
                  >
                    <ShieldAlert size={14} /> Direct Modify / Postpone
                  </button>
                )}
                {!isClosed && (
                  <button
                    type="button"
                    className={`lifecycle-tab ${activeTab === 'adminCancel' ? 'active' : ''}`}
                    onClick={() => { setActiveTab('adminCancel'); setError(''); setSuccess(''); }}
                  >
                    <XCircle size={14} /> Cancel Event
                  </button>
                )}
                <button
                  type="button"
                  className={`lifecycle-tab ${activeTab === 'history' ? 'active' : ''}`}
                  onClick={() => { setActiveTab('history'); setError(''); setSuccess(''); }}
                >
                  <History size={14} /> Activity Timeline
                </button>
              </>
            )}
          </div>

          {error && (
            <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
              <AlertCircle size={16} />
              <span>{error}</span>
            </div>
          )}
          {success && (
            <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
              <CheckCircle2 size={16} />
              <span>{success}</span>
            </div>
          )}

          {/* TAB 1: Faculty Direct Details Edit */}
          {activeTab === 'details' && canDirectEditFaculty && (
            <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleFacultyDirectSave}>
              <div className="alert alert-info" style={{ marginBottom: '1rem', fontSize: '0.84rem' }}>
                Non-resource details (title, description, equipment, setup remarks) update immediately. Venue, date, time, or capacity changes require administrative approval.
              </div>
              <div className="form-group">
                <FormFieldLabel required>Event Title</FormFieldLabel>
                <input type="text" className="form-control" value={title} onChange={(e) => setTitle(e.target.value)} required />
              </div>
              <div className="form-group">
                <FormFieldLabel optional>Event Purpose / Description</FormFieldLabel>
                <textarea className="form-control" rows={3} value={purpose} onChange={(e) => setPurpose(e.target.value)} />
              </div>
              <div className="form-grid-2">
                <div className="form-group">
                  <FormFieldLabel optional>Equipment Requirements</FormFieldLabel>
                  <input type="text" className="form-control" value={equipment} onChange={(e) => setEquipment(e.target.value)} />
                </div>
                <div className="form-group">
                  <FormFieldLabel optional>Setup Requirements</FormFieldLabel>
                  <input type="text" className="form-control" value={setup} onChange={(e) => setSetup(e.target.value)} />
                </div>
              </div>
              <div className="form-group">
                <FormFieldLabel optional>Additional Remarks / Contact Notes</FormFieldLabel>
                <input type="text" className="form-control" value={remarks} onChange={(e) => setRemarks(e.target.value)} />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem' }}>
                <button type="submit" className="btn btn-primary" disabled={submitting}>
                  {submitting ? 'Saving...' : 'Save Event Details'}
                </button>
              </div>
            </form>
          )}

          {/* TAB 2 & 3: Postponement / Date-Time / Venue Change Request */}
          {(activeTab === 'postpone' || activeTab === 'venue') && canRequestChanges && (
            <form ref={changeFormRef} onKeyDown={handleChangeKeyDown} onSubmit={(e) => e.preventDefault()}>
              <div className="comparison-banner">
                <strong>Current Confirmed Slot:</strong> {booking.venueName} &bull; {formatBookingSlot(booking.eventDate, booking.startTime, booking.endTime, booking.wholeDay)} &bull; {booking.attendees} attendees
              </div>

              <div className="form-grid-2" style={{ marginTop: '1rem' }}>
                <div className="form-group">
                  <FormFieldLabel required>Target Venue</FormFieldLabel>
                  <select
                    className="form-control"
                    value={proposedVenueId}
                    onChange={(e) => { setProposedVenueId(e.target.value); setAvailability(null); }}
                    required
                  >
                    {venues.map((v) => (
                      <option key={v.id} value={v.id}>{v.name} (Cap: {v.capacity})</option>
                    ))}
                  </select>
                </div>
                <div className="form-group">
                  <FormFieldLabel required>Expected Attendance</FormFieldLabel>
                  <input
                    type="number"
                    min="1"
                    className="form-control"
                    value={proposedAttendees}
                    onChange={(e) => setProposedAttendees(e.target.value)}
                    required
                  />
                </div>
              </div>

              <div className="form-group" style={{ marginBottom: '0.85rem' }}>
                <FormFieldLabel required>Booking Duration</FormFieldLabel>
                <div style={{ display: 'inline-flex', border: '1px solid var(--color-border)', borderRadius: '6px', overflow: 'hidden', background: 'var(--color-surface)' }}>
                  <button
                    type="button"
                    className={`btn btn-sm ${!proposedWholeDay ? 'btn-primary' : 'btn-ghost'}`}
                    style={{ borderRadius: 0 }}
                    onClick={() => { setProposedWholeDay(false); setAvailability(null); }}
                  >
                    Specific Time
                  </button>
                  <button
                    type="button"
                    className={`btn btn-sm ${proposedWholeDay ? 'btn-primary' : 'btn-ghost'}`}
                    style={{ borderRadius: 0 }}
                    onClick={() => { setProposedWholeDay(true); setAvailability(null); }}
                  >
                    Whole Day
                  </button>
                </div>
              </div>

              <div className={proposedWholeDay ? 'form-grid-2' : 'form-grid-3'}>
                <div className="form-group">
                  <FormFieldLabel required>Proposed Event Date</FormFieldLabel>
                  <UnifiedDatePicker
                    value={proposedDate}
                    min={proposedWholeDay ? getTomorrowIso() : getTodayIso()}
                    onChange={(val) => { setProposedDate(val); setAvailability(null); }}
                    ariaLabel="Proposed Event Date"
                    required
                  />
                </div>
                {!proposedWholeDay ? (
                  <>
                    <div className="form-group">
                      <FormFieldLabel htmlFor="faculty-proposed-start" required>Proposed Start Time</FormFieldLabel>
                      <TimeSlotPicker
                        id="faculty-proposed-start"
                        value={proposedStart}
                        onChange={(val) => { setProposedStart(val); setAvailability(null); }}
                        placeholder="Select start time"
                        required
                      />
                    </div>
                    <div className="form-group">
                      <FormFieldLabel htmlFor="faculty-proposed-end" required>Proposed End Time</FormFieldLabel>
                      <TimeSlotPicker
                        id="faculty-proposed-end"
                        value={proposedEnd}
                        onChange={(val) => { setProposedEnd(val); setAvailability(null); }}
                        placeholder="Select end time"
                        minTime={proposedStart}
                        required
                      />
                    </div>
                  </>
                ) : (
                  <div className="form-group" style={{ display: 'flex', alignItems: 'flex-end' }}>
                    <div className="form-hint" style={{ padding: '0.5rem 0.75rem', background: 'var(--color-bg-subtle, #f8fafc)', borderRadius: '6px', border: '1px solid var(--color-border)', width: '100%' }}>
                      Whole Day reserves the venue for the entire selected future date (00:00 – 23:59).
                    </div>
                  </div>
                )}
              </div>

              <div style={{ marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleCheckAvailability} disabled={checkingAvail}>
                  {checkingAvail ? 'Checking...' : 'Check Proposed Slot Availability'}
                </button>
                {availability && (
                  <span
                    className={`status-badge ${availability.available ? 'status-approved' : 'status-rejected'}`}
                    style={{ whiteSpace: 'normal', lineHeight: 1.35 }}
                  >
                    {availability.available
                      ? 'Slot Available (30-min buffer respected)'
                      : `Conflict: ${availability.message}`}
                  </span>
                )}
              </div>

              <div className="form-group">
                <FormFieldLabel required>Reason for {activeTab === 'venue' ? 'Venue Change' : 'Postponement / Rescheduling'}</FormFieldLabel>
                <textarea
                  className="form-control"
                  rows={3}
                  placeholder="Explain why this change is required..."
                  value={changeReason}
                  onChange={(e) => setChangeReason(e.target.value)}
                  required
                />
              </div>
              <div className="form-group">
                <FormFieldLabel optional>Additional Remarks</FormFieldLabel>
                <input
                  type="text"
                  className="form-control"
                  value={changeRemarks}
                  onChange={(e) => setChangeRemarks(e.target.value)}
                />
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={submitting}
                  onClick={() => handleSubmitChangeRequest(activeTab === 'venue' ? 'VENUE_CHANGE' : inferPostponeRequestType())}
                >
                  <Send size={15} />
                  {submitting ? 'Submitting...' : activeTab === 'venue' ? 'Submit Venue Change Request' : 'Submit Postponement Request'}
                </button>
              </div>
            </form>
          )}

          {/* TAB 4: Faculty Cancellation Request */}
          {activeTab === 'cancel' && canRequestChanges && (
            <form ref={cancelFormRef} onKeyDown={handleCancelKeyDown} onSubmit={(e) => e.preventDefault()}>
              <div className="alert alert-warning" style={{ marginBottom: '1rem' }}>
                Your confirmed booking remains active until an administrator approves this cancellation request.
              </div>
              <div className="form-group">
                <FormFieldLabel required>Cancellation Reason</FormFieldLabel>
                <textarea
                  className="form-control"
                  rows={3}
                  placeholder="Provide the reason for cancelling this event..."
                  value={changeReason}
                  onChange={(e) => setChangeReason(e.target.value)}
                  required
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={submitting}
                  onClick={() => handleSubmitChangeRequest('CANCELLATION')}
                >
                  <XCircle size={15} />
                  {submitting ? 'Submitting...' : 'Submit Cancellation Request'}
                </button>
              </div>
            </form>
          )}

          {/* ADMIN DIRECT MANAGE */}
          {activeTab === 'adminManage' && mode === 'admin' && !isClosed && (
            <form ref={adminFormRef} onKeyDown={handleAdminKeyDown} onSubmit={(e) => e.preventDefault()}>
              <div className="form-group">
                <FormFieldLabel required>Event Title</FormFieldLabel>
                <input type="text" className="form-control" value={title} onChange={(e) => setTitle(e.target.value)} required />
              </div>
              <div className="form-group">
                <FormFieldLabel optional>Purpose / Description</FormFieldLabel>
                <textarea className="form-control" rows={2} value={purpose} onChange={(e) => setPurpose(e.target.value)} />
              </div>
              <div className="form-grid-2">
                <div className="form-group">
                  <FormFieldLabel required>Venue</FormFieldLabel>
                  <select className="form-control" value={proposedVenueId} onChange={(e) => { setProposedVenueId(e.target.value); setAvailability(null); }} required>
                    {venues.map((v) => (
                      <option key={v.id} value={v.id}>{v.name} (Cap: {v.capacity})</option>
                    ))}
                  </select>
                </div>
                <div className="form-group">
                  <FormFieldLabel required>Expected Attendees</FormFieldLabel>
                  <input type="number" min="1" className="form-control" value={proposedAttendees} onChange={(e) => setProposedAttendees(e.target.value)} required />
                </div>
              </div>
              <div className="form-group" style={{ marginBottom: '0.85rem' }}>
                <FormFieldLabel required>Booking Duration</FormFieldLabel>
                <div style={{ display: 'inline-flex', border: '1px solid var(--color-border)', borderRadius: '6px', overflow: 'hidden', background: 'var(--color-surface)' }}>
                  <button
                    type="button"
                    className={`btn btn-sm ${!proposedWholeDay ? 'btn-primary' : 'btn-ghost'}`}
                    style={{ borderRadius: 0 }}
                    onClick={() => { setProposedWholeDay(false); setAvailability(null); }}
                  >
                    Specific Time
                  </button>
                  <button
                    type="button"
                    className={`btn btn-sm ${proposedWholeDay ? 'btn-primary' : 'btn-ghost'}`}
                    style={{ borderRadius: 0 }}
                    onClick={() => { setProposedWholeDay(true); setAvailability(null); }}
                  >
                    Whole Day
                  </button>
                </div>
              </div>

              <div className={proposedWholeDay ? 'form-grid-2' : 'form-grid-3'}>
                <div className="form-group">
                  <FormFieldLabel required>Event Date</FormFieldLabel>
                  <UnifiedDatePicker
                    value={proposedDate}
                    min={proposedWholeDay ? getTomorrowIso() : getTodayIso()}
                    onChange={(val) => { setProposedDate(val); setAvailability(null); }}
                    ariaLabel="Event Date"
                    required
                  />
                </div>
                {!proposedWholeDay ? (
                  <>
                    <div className="form-group">
                      <FormFieldLabel htmlFor="admin-proposed-start" required>Start Time</FormFieldLabel>
                      <TimeSlotPicker
                        id="admin-proposed-start"
                        value={proposedStart}
                        onChange={(val) => { setProposedStart(val); setAvailability(null); }}
                        placeholder="Select start time"
                        required
                      />
                    </div>
                    <div className="form-group">
                      <FormFieldLabel htmlFor="admin-proposed-end" required>End Time</FormFieldLabel>
                      <TimeSlotPicker
                        id="admin-proposed-end"
                        value={proposedEnd}
                        onChange={(val) => { setProposedEnd(val); setAvailability(null); }}
                        placeholder="Select end time"
                        minTime={proposedStart}
                        required
                      />
                    </div>
                  </>
                ) : (
                  <div className="form-group" style={{ display: 'flex', alignItems: 'flex-end' }}>
                    <div className="form-hint" style={{ padding: '0.5rem 0.75rem', background: 'var(--color-bg-subtle, #f8fafc)', borderRadius: '6px', border: '1px solid var(--color-border)', width: '100%' }}>
                      Whole Day reserves the venue for the entire selected future date (00:00 – 23:59).
                    </div>
                  </div>
                )}
              </div>
              <div className="form-grid-2">
                <div className="form-group">
                  <FormFieldLabel optional>Equipment Requirements</FormFieldLabel>
                  <input type="text" className="form-control" value={equipment} onChange={(e) => setEquipment(e.target.value)} />
                </div>
                <div className="form-group">
                  <FormFieldLabel optional>Setup Requirements</FormFieldLabel>
                  <input type="text" className="form-control" value={setup} onChange={(e) => setSetup(e.target.value)} />
                </div>
              </div>
              <div className="form-group">
                <FormFieldLabel optional>Additional Remarks / Notes</FormFieldLabel>
                <input type="text" className="form-control" value={remarks} onChange={(e) => setRemarks(e.target.value)} />
              </div>
              <div style={{ marginBottom: '1rem', display: 'flex', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleCheckAvailability} disabled={checkingAvail}>
                  {checkingAvail ? 'Checking...' : 'Check Slot Availability'}
                </button>
                {availability && (
                  <span
                    className={`status-badge ${availability.available ? 'status-approved' : 'status-rejected'}`}
                    style={{ whiteSpace: 'normal', lineHeight: 1.35 }}
                  >
                    {availability.available
                      ? 'Slot Available (30-min buffer respected)'
                      : `Conflict: ${availability.message}`}
                  </span>
                )}
              </div>
              <div className="form-group">
                <FormFieldLabel required>Administrative Reason (Sent to Faculty &amp; Recorded in History)</FormFieldLabel>
                <textarea
                  className="form-control"
                  rows={2}
                  placeholder="Reason for direct administrative update..."
                  value={adminReason}
                  onChange={(e) => setAdminReason(e.target.value)}
                  required
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={submitting || !adminReason.trim()}
                  onClick={() => setConfirmSaveOpen(true)}
                >
                  Apply Administrative Update
                </button>
              </div>
            </form>
          )}

          {/* ADMIN DIRECT CANCEL */}
          {activeTab === 'adminCancel' && mode === 'admin' && !isClosed && (
            <div>
              <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                Cancelling this event will immediately release the venue slot, close any pending change requests, and notify the faculty organiser.
              </div>
              <div className="form-group">
                <label className="form-label">Cancellation Reason *</label>
                <textarea
                  className="form-control"
                  rows={3}
                  placeholder="Enter reason for cancelling this event..."
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={submitting || !cancelReason.trim()}
                  onClick={() => setConfirmCancelOpen(true)}
                >
                  Cancel Event
                </button>
              </div>
            </div>
          )}

          {/* REQUESTS & TIMELINE TAB */}
          {activeTab === 'history' && (
            <div>
              {requests.length > 0 && (
                <div style={{ marginBottom: '1.5rem' }}>
                  <h4 style={{ fontSize: '0.92rem', marginBottom: '0.65rem', color: 'var(--color-ksit-navy)' }}>
                    Change Requests for This Event
                  </h4>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
                    {requests.map((cr) => (
                      <div key={cr.id} className="change-req-mini-card">
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                          <strong>{cr.requestType.replaceAll('_', ' ')}</strong>
                          <span className={`status-badge status-${cr.status.toLowerCase()}`}>{cr.status}</span>
                        </div>
                        {cr.requestType !== 'CANCELLATION' && cr.proposedEventDate && (
                          <div style={{ fontSize: '0.82rem', color: 'var(--color-text-secondary)', marginTop: '0.3rem' }}>
                            Proposed: {cr.proposedVenueName} &bull; {formatBookingSlot(cr.proposedEventDate, cr.proposedStartTime, cr.proposedEndTime, cr.proposedWholeDay)}
                          </div>
                        )}
                        <div style={{ fontSize: '0.82rem', marginTop: '0.25rem' }}>
                          <strong>Reason:</strong> {cr.reason}
                        </div>
                        {cr.reviewRemarks && (
                          <div style={{ fontSize: '0.82rem', color: cr.status === 'REJECTED' ? '#991b1b' : '#065f46', marginTop: '0.25rem' }}>
                            <strong>Admin Remarks:</strong> {cr.reviewRemarks}
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <h4 style={{ fontSize: '0.92rem', marginBottom: '0.75rem', color: 'var(--color-ksit-navy)' }}>
                Chronological Activity Timeline
              </h4>
              <EventTimelineList bookingId={booking.id} />
            </div>
          )}
        </div>

        <div className="modal-footer">
          <button type="button" className="btn btn-secondary" onClick={onClose}>Close</button>
        </div>

        <ConfirmationDialog
          isOpen={confirmSaveOpen}
          title="Confirm Administrative Event Update"
          message="Are you sure you want to directly modify this event? The faculty organiser will be notified and this change will be logged in the event timeline."
          confirmText="Confirm Update"
          loading={submitting}
          onConfirm={handleAdminDirectSave}
          onCancel={() => setConfirmSaveOpen(false)}
        />

        <ConfirmationDialog
          isOpen={confirmCancelOpen}
          title="Confirm Event Cancellation"
          message="This will immediately cancel the event, release the venue slot, and notify the faculty organiser."
          confirmText="Confirm Cancellation"
          isDanger={true}
          loading={submitting}
          onConfirm={handleAdminCancelEvent}
          onCancel={() => setConfirmCancelOpen(false)}
        />
      </div>
    </div>
  );
}
