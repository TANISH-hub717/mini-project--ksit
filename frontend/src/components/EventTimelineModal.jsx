import React, { useEffect, useState } from 'react';
import { api } from '../services/api';
import { History, X, Clock, User, ArrowRight, AlertCircle } from 'lucide-react';
import { formatDateTime } from '../utils/dateFormat';

const ACTION_LABELS = {
  BOOKING_SUBMITTED: { label: 'Booking Submitted', tone: 'pending' },
  BOOKING_APPROVED: { label: 'Booking Approved', tone: 'approved' },
  BOOKING_REJECTED: { label: 'Booking Rejected', tone: 'rejected' },
  DETAILS_EDITED: { label: 'Event Details Edited', tone: 'info' },
  POSTPONEMENT_REQUESTED: { label: 'Postponement Requested', tone: 'pending' },
  VENUE_CHANGE_REQUESTED: { label: 'Venue Change Requested', tone: 'pending' },
  TIME_CHANGE_REQUESTED: { label: 'Date/Time Change Requested', tone: 'pending' },
  ATTENDANCE_CHANGE_REQUESTED: { label: 'Attendance Change Requested', tone: 'pending' },
  CANCELLATION_REQUESTED: { label: 'Cancellation Requested', tone: 'warning' },
  CHANGE_APPROVED: { label: 'Change Request Approved', tone: 'approved' },
  CHANGE_REJECTED: { label: 'Change Request Rejected', tone: 'rejected' },
  CANCELLATION_REJECTED: { label: 'Cancellation Rejected', tone: 'rejected' },
  EVENT_RESCHEDULED: { label: 'Event Rescheduled', tone: 'approved' },
  VENUE_CHANGED: { label: 'Venue Changed', tone: 'approved' },
  EVENT_CANCELLED: { label: 'Event Cancelled', tone: 'cancelled' },
  ADMIN_DIRECT_EDIT: { label: 'Modified by Administrator', tone: 'info' },
  EVENT_COMPLETED: { label: 'Event Completed', tone: 'approved' }
};

export function EventTimelineList({ bookingId }) {
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    const load = async () => {
      try {
        setLoading(true);
        setError('');
        const res = await api.getEventHistory(bookingId);
        if (active) setHistory(res.data || []);
      } catch (err) {
        if (active) setError(err.message || 'Failed to load event activity history.');
      } finally {
        if (active) setLoading(false);
      }
    };
    if (bookingId) load();
    return () => { active = false; };
  }, [bookingId]);

  if (loading) {
    return <div className="loading-state">Loading event activity timeline...</div>;
  }

  if (error) {
    return (
      <div className="alert alert-error">
        <AlertCircle size={18} />
        <span>{error}</span>
      </div>
    );
  }

  if (history.length === 0) {
    return <div className="empty-state">No activity history recorded for this event yet.</div>;
  }

  return (
    <div className="event-timeline">
      {history.map((item) => {
        const meta = ACTION_LABELS[item.actionType] || { label: item.actionType, tone: 'info' };
        return (
          <div key={item.id} className={`timeline-item tone-${meta.tone}`}>
            <div className="timeline-marker" />
            <div className="timeline-card">
              <div className="timeline-card-header">
                <span className={`timeline-action-badge tone-${meta.tone}`}>{meta.label}</span>
                <span className="timeline-timestamp">
                  <Clock size={12} /> {formatDateTime(item.createdAt)}
                </span>
              </div>

              {(item.previousValue || item.newValue) && (
                <div className="timeline-values">
                  {item.previousValue && (
                    <div className="timeline-val-box prev">
                      <span className="timeline-val-label">Previous</span>
                      <span>{item.previousValue}</span>
                    </div>
                  )}
                  {item.previousValue && item.newValue && (
                    <ArrowRight size={14} className="timeline-arrow" />
                  )}
                  {item.newValue && (
                    <div className="timeline-val-box next">
                      <span className="timeline-val-label">Updated</span>
                      <span>{item.newValue}</span>
                    </div>
                  )}
                </div>
              )}

              {item.reason && (
                <div className="timeline-reason">
                  <strong>Remarks:</strong> {item.reason}
                </div>
              )}

              <div className="timeline-actor">
                <User size={12} />
                <span>{item.actorName}</span>
                <span className="timeline-role-pill">
                  {item.actorRole === 'ROLE_ADMIN' ? 'Administrator' : 'Faculty'}
                </span>
              </div>
            </div>
          </div>
        );
      })}
    </div>
  );
}

export default function EventTimelineModal({ isOpen, booking, onClose }) {
  if (!isOpen || !booking) return null;

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-dialog" style={{ maxWidth: '680px' }} onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <History size={20} style={{ color: 'var(--color-ksit-navy)' }} />
            <div>
              <h3 className="modal-title">Event Activity Timeline</h3>
              <div style={{ fontSize: '0.8rem', color: 'var(--color-text-muted)' }}>
                {booking.title} ({booking.bookingReference})
              </div>
            </div>
          </div>
          <button type="button" className="btn-close" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ maxHeight: '70vh', overflowY: 'auto' }}>
          <EventTimelineList bookingId={booking.id} />
        </div>

        <div className="modal-footer">
          <button type="button" className="btn btn-secondary" onClick={onClose}>Close</button>
        </div>
      </div>
    </div>
  );
}
