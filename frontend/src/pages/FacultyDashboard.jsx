import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import EventManagementModal from '../components/EventManagementModal';
import EventTimelineModal from '../components/EventTimelineModal';
import { formatDate, formatBookingSlot, formatTime12 } from '../utils/dateFormat';
import { 
  Building2, 
  Calendar, 
  Clock, 
  CheckCircle, 
  PlusCircle,
  SlidersHorizontal,
  History,
  Users,
  X
} from 'lucide-react';

export default function FacultyDashboard() {
  const { user } = useAuth();
  const location = useLocation();
  const [transferNotice, setTransferNotice] = useState(
    () => location.state?.adminTransferSuccess || ''
  );

  const [bookings, setBookings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [managedBooking, setManagedBooking] = useState(null);
  const [timelineBooking, setTimelineBooking] = useState(null);

  const loadBookings = useCallback(() => {
    setLoading(true);
    api.getMyBookings().then(res => {
      if (res.success && res.data) {
        setBookings(res.data);
      }
    }).catch(err => {
      console.warn('Could not fetch user bookings:', err.message);
    }).finally(() => {
      setLoading(false);
    });
  }, []);

  useEffect(() => {
    loadBookings();
  }, [loadBookings]);

  // Compute metrics
  const pendingCount = bookings.filter(b => b.status === 'PENDING').length;
  const approvedCount = bookings.filter(b => b.status === 'APPROVED').length;
  const totalCount = bookings.length;

  const todayStr = useMemo(() => {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  }, []);
  const upcomingBookings = bookings
    .filter(b => b.status === 'APPROVED' && b.eventDate >= todayStr)
    .sort((a, b) => a.eventDate.localeCompare(b.eventDate) || a.startTime.localeCompare(b.startTime));

  const recentBookings = [...bookings].slice(0, 5);

  const getStatusBadge = (status) => {
    switch (status) {
      case 'APPROVED':
        return <span className="status-badge confirmed">Approved</span>;
      case 'PENDING':
        return <span className="status-badge status-pending">Pending Review</span>;
      case 'REJECTED':
        return <span className="status-badge status-rejected">Rejected</span>;
      case 'CANCELLED':
        return <span className="status-badge cancelled">Cancelled</span>;
      default:
        return <span className="status-badge">{status}</span>;
    }
  };

  return (
    <div className="faculty-dashboard">
      {transferNotice && (
        <div
          className="alert alert-success"
          role="status"
          style={{ marginBottom: '1.25rem', justifyContent: 'space-between', alignItems: 'center' }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
            <CheckCircle size={18} />
            <span>{transferNotice}</span>
          </div>
          <button
            type="button"
            className="btn-close"
            onClick={() => setTransferNotice('')}
            aria-label="Dismiss notification"
          >
            <X size={16} />
          </button>
        </div>
      )}

      {/* Welcome Banner */}
      <div className="dashboard-welcome-banner">
        <div className="welcome-info">
          <div className="page-eyebrow-row">
            <span className="role-tag user">KSIT FACULTY PORTAL</span>
            <span className="page-eyebrow-meta">&bull; K.S. Institute of Technology</span>
          </div>
          <h2>Welcome, {user?.fullName || 'Faculty Member'}</h2>
          <p>
            {user?.designation || 'Faculty'} &bull; {user?.department || user?.departmentName || 'Academic Department'} {user?.staffId ? `• Staff ID: ${user.staffId}` : ''}
          </p>
        </div>

        <div className="welcome-actions">
          <Link to="/book" className="btn btn-primary">
            <PlusCircle size={16} />
            <span>Book Venue</span>
          </Link>
          <Link to="/calendar" className="btn btn-secondary">
            <Calendar size={16} />
            <span>Campus Schedule</span>
          </Link>
        </div>
      </div>

      {/* Metrics Cards */}
      <div className="stats-cards-grid">
        <div className="stat-card stat-card--approved">
          <div className="stat-card-header">
            <span className="stat-card-title">Approved Bookings</span>
            <div className="stat-card-icon stat-icon-approved">
              <CheckCircle size={24} />
            </div>
          </div>
          <div className="stat-card-value">{approvedCount}</div>
          <div className="stat-card-desc">Scheduled confirmed campus events</div>
        </div>

        <div className="stat-card stat-card--pending">
          <div className="stat-card-header">
            <span className="stat-card-title">Pending Approvals</span>
            <div className="stat-card-icon stat-icon-pending">
              <Clock size={24} />
            </div>
          </div>
          <div className="stat-card-value">{pendingCount}</div>
          <div className="stat-card-desc">Under review by administration</div>
        </div>

        <div className="stat-card stat-card--total">
          <div className="stat-card-header">
            <span className="stat-card-title">Total Requests</span>
            <div className="stat-card-icon stat-icon-neutral">
              <Building2 size={24} />
            </div>
          </div>
          <div className="stat-card-value">{totalCount}</div>
          <div className="stat-card-desc">All historical reservation entries</div>
        </div>
      </div>

      {/* Main Content Split: Upcoming Events & Recent Requests */}
      <div className="dashboard-split-grid">
        {/* Upcoming Confirmed Events */}
        <div className="dashboard-panel">
          <div className="panel-header">
            <h3>Upcoming Confirmed Events</h3>
            <Link to="/bookings" className="panel-link">View all</Link>
          </div>

          <div className="panel-body">
            {loading ? (
              <p style={{ color: 'var(--color-text-muted)' }}>Loading events...</p>
            ) : upcomingBookings.length === 0 ? (
              <div className="panel-empty">
                <Calendar size={32} style={{ color: 'var(--color-text-muted)', marginBottom: '0.5rem' }} />
                <p>No upcoming confirmed events scheduled.</p>
                <Link to="/book" className="btn btn-secondary btn-sm" style={{ marginTop: '0.5rem' }}>
                  Request a Venue Now
                </Link>
              </div>
            ) : (
              <div className="panel-list">
                {upcomingBookings.slice(0, 4).map(b => (
                  <div key={b.id} className="panel-item">
                    <div className="panel-item-main">
                      <h4>{b.title}</h4>
                      <p className="panel-item-sub">
                        {b.venueName} • {b.wholeDay ? 'Whole Day' : `${formatTime12(b.startTime)} - ${formatTime12(b.endTime)}`}
                      </p>
                    </div>
                    <div className="panel-item-side">
                      <span className="panel-date-badge">{formatDate(b.eventDate)}</span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Recent Activity / Requests */}
        <div className="dashboard-panel">
          <div className="panel-header">
            <h3>Recent Booking Requests</h3>
            <Link to="/bookings" className="panel-link">Manage bookings</Link>
          </div>

          <div className="panel-body">
            {loading ? (
              <p style={{ color: 'var(--color-text-muted)' }}>Loading requests...</p>
            ) : recentBookings.length === 0 ? (
              <div className="panel-empty">
                <Clock size={32} style={{ color: 'var(--color-text-muted)', marginBottom: '0.5rem' }} />
                <p>You have not made any venue requests yet.</p>
              </div>
            ) : (
              <div className="panel-list">
                {recentBookings.map(b => (
                  <div key={b.id} className="panel-item">
                    <div className="panel-item-main">
                      <div className="panel-item-title-row">
                        <h4>{b.title}</h4>
                        {getStatusBadge(b.status)}
                      </div>
                      <p className="panel-item-sub">
                        {b.venueName} &bull; Date: {formatDate(b.eventDate)}
                      </p>
                    </div>
                    <div className="panel-item-side">
                      <span className="booking-ref">{b.bookingReference}</span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Dedicated My Events Lifecycle Section */}
      <div className="dashboard-panel my-events-panel">
        <div className="panel-header">
          <div>
            <h3>My Events</h3>
            <p className="panel-subtitle">
              Edit event details, request postponement or venue changes, request cancellation, or view activity history.
            </p>
          </div>
          <Link to="/bookings" className="panel-link">View all in My Requisitions</Link>
        </div>

        <div className="panel-body">
          {loading ? (
            <p className="dashboard-loading-text">Loading your events...</p>
          ) : bookings.length === 0 ? (
            <div className="panel-empty">
              <Calendar size={32} style={{ color: 'var(--color-text-muted)', marginBottom: '0.5rem' }} />
              <p>You have not created any events yet.</p>
              <Link to="/book" className="btn btn-primary btn-sm" style={{ marginTop: '0.5rem' }}>
                Book a Venue
              </Link>
            </div>
          ) : (
            <div className="my-events-grid">
              {bookings.map((ev) => {
                const isPastCompleted = ev.status === 'APPROVED' && new Date(`${ev.eventDate}T${ev.endTime}`) < new Date();
                const statusVariant = isPastCompleted ? 'completed' : (ev.status || 'default').toLowerCase();
                return (
                  <div key={ev.id} className={`my-event-card my-event-card--${statusVariant}`}>
                    <div className="my-event-card-top">
                      <div className="my-event-badges">
                        {isPastCompleted ? (
                          <span className="status-badge confirmed">Completed</span>
                        ) : (
                          getStatusBadge(ev.status)
                        )}
                        {ev.hasPendingChangeRequest && (
                          <span className="status-badge pending">Change Pending</span>
                        )}
                      </div>
                      <span className="booking-ref">{ev.bookingReference}</span>
                    </div>

                    <h4 className="my-event-title">{ev.title}</h4>
                    <div className="my-event-type">{ev.purpose || ev.departmentName || 'Campus Event'}</div>

                    <div className="my-event-meta">
                      <div><Building2 size={15} /> <span>{ev.venueName}</span></div>
                      <div><Calendar size={15} /> <span>{formatBookingSlot(ev.eventDate, ev.startTime, ev.endTime, ev.wholeDay)}</span></div>
                      <div><Users size={15} /> <span>{ev.attendees} attendees</span></div>
                    </div>

                    <div className="my-event-footer">
                      <span className="my-event-updated">
                        Updated: {formatDate(ev.updatedAt || ev.createdAt)}
                      </span>
                      <div className="my-event-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => setTimelineBooking(ev)}
                          title="View Event History"
                        >
                          <History size={14} /> History
                        </button>
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          onClick={() => setManagedBooking(ev)}
                        >
                          <SlidersHorizontal size={14} /> Manage Event
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      <EventManagementModal
        isOpen={Boolean(managedBooking)}
        booking={managedBooking}
        mode="faculty"
        onClose={() => setManagedBooking(null)}
        onUpdated={() => loadBookings()}
      />

      <EventTimelineModal
        isOpen={Boolean(timelineBooking)}
        booking={timelineBooking}
        onClose={() => setTimelineBooking(null)}
      />
    </div>
  );
}
