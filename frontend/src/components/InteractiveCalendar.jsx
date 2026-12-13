import React, { useState, useMemo, useRef } from 'react';
import { formatDate, formatBookingSlot } from '../utils/dateFormat';
import { 
  ChevronLeft, 
  ChevronRight, 
  Clock, 
  Users, 
  Building2, 
  User as UserIcon, 
  CheckCircle, 
  XCircle, 
  AlertCircle,
  X
} from 'lucide-react';

function formatLocalIsoDate(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function getMonthBounds(date) {
  const y = date.getFullYear();
  const m = date.getMonth();
  const fromDate = formatLocalIsoDate(new Date(y, m, 1));
  const toDate = formatLocalIsoDate(new Date(y, m + 1, 0));
  return { fromDate, toDate };
}

export default function InteractiveCalendar({ 
  bookings = [], 
  venues = [], 
  departments = [], 
  isAdmin = false, 
  currentUserId = null,
  isLoading = false,
  onSelectSlotToBook,
  onManageBooking,
  onReviewBooking,
  onCancelBooking,
  onMonthChange
}) {
  const [currentDate, setCurrentDate] = useState(() => new Date());
  const currentDateRef = useRef(currentDate);
  const todayStr = useMemo(() => formatLocalIsoDate(new Date()), []);
  const [selectedBooking, setSelectedBooking] = useState(null);
  const [selectedDayStr, setSelectedDayStr] = useState(null);
  const [rejectionReason, setRejectionReason] = useState('');
  const [showRejectInput, setShowRejectInput] = useState(false);

  // Filters
  const [filterVenueId, setFilterVenueId] = useState('');
  const [filterDeptId, setFilterDeptId] = useState('');
  const [filterStatus, setFilterStatus] = useState('');

  // Navigation handlers
  const navigateToMonth = (targetDate) => {
    const active = currentDateRef.current;
    const changed =
      targetDate.getFullYear() !== active.getFullYear() ||
      targetDate.getMonth() !== active.getMonth();
    if (!changed) return;
    currentDateRef.current = targetDate;
    setCurrentDate(targetDate);
    if (onMonthChange) {
      const { fromDate, toDate } = getMonthBounds(targetDate);
      onMonthChange(fromDate, toDate);
    }
  };

  const handlePrev = () => {
    const active = currentDateRef.current;
    navigateToMonth(new Date(active.getFullYear(), active.getMonth() - 1, 1));
  };

  const handleNext = () => {
    const active = currentDateRef.current;
    navigateToMonth(new Date(active.getFullYear(), active.getMonth() + 1, 1));
  };

  const handleToday = () => {
    navigateToMonth(new Date());
  };

  // Filter bookings
  const filteredBookings = useMemo(() => bookings.filter(b => {
    if (filterVenueId && b.venueId !== Number(filterVenueId)) return false;
    if (filterDeptId && b.departmentCellId !== Number(filterDeptId)) return false;
    if (filterStatus && b.status !== filterStatus) return false;
    return true;
  }), [bookings, filterVenueId, filterDeptId, filterStatus]);

  // Month grid calculations
  const year = currentDate.getFullYear();
  const month = currentDate.getMonth();
  const firstDayOfMonth = new Date(year, month, 1).getDay(); // 0 is Sunday
  const daysInMonth = new Date(year, month + 1, 0).getDate();

  const monthNames = [
    'January', 'February', 'March', 'April', 'May', 'June',
    'July', 'August', 'September', 'October', 'November', 'December'
  ];

  const getBookingsForDate = (dateStr) => {
    return filteredBookings
      .filter(b => b.eventDate === dateStr)
      .sort((a, b) => (a.startTime || '').localeCompare(b.startTime || '') || (a.endTime || '').localeCompare(b.endTime || ''));
  };

  const selectedDayBookings = useMemo(() => {
    if (!selectedDayStr) return [];
    return filteredBookings
      .filter(b => b.eventDate === selectedDayStr)
      .sort((a, b) => (a.startTime || '').localeCompare(b.startTime || '') || (a.endTime || '').localeCompare(b.endTime || ''));
  }, [filteredBookings, selectedDayStr]);

  const getStatusClass = (status) => {
    switch (status) {
      case 'APPROVED': return 'status-approved';
      case 'PENDING': return 'status-pending';
      case 'REJECTED': return 'status-rejected';
      case 'CANCELLED': return 'status-cancelled';
      default: return '';
    }
  };

  const handleEventClick = (e, booking) => {
    e.stopPropagation();
    setSelectedBooking(booking);
    setShowRejectInput(false);
    setRejectionReason('');
  };

  const handleDayClick = (dateStr, dayBookings) => {
    const isPast = dateStr < todayStr;
    if (dayBookings.length > 0) {
      setSelectedDayStr(dateStr);
      return;
    }
    if (isPast) return;
    if (onSelectSlotToBook) {
      onSelectSlotToBook(dateStr, filterVenueId);
    }
  };

  const handleMoreClick = (e, dateStr) => {
    e.stopPropagation();
    setSelectedDayStr(dateStr);
  };

  const renderMonthView = () => {
    const calendarCells = [];

    // Empty lead cells
    for (let i = 0; i < firstDayOfMonth; i++) {
      calendarCells.push(<div key={`empty-${i}`} className="calendar-day-cell empty" />);
    }

    // Days in current month
    for (let day = 1; day <= daysInMonth; day++) {
      const monthStr = String(month + 1).padStart(2, '0');
      const dayStr = String(day).padStart(2, '0');
      const dateStr = `${year}-${monthStr}-${dayStr}`;
      const dayBookings = getBookingsForDate(dateStr);
      const isToday = dateStr === todayStr;
      const isPast = dateStr < todayStr;
      const isInteractive = dayBookings.length > 0 || !isPast;

      calendarCells.push(
        <div 
          key={dateStr} 
          className={`calendar-day-cell ${isToday ? 'today' : ''} ${isPast ? 'past' : ''} ${!isInteractive ? 'non-interactive' : ''}`}
          onClick={() => handleDayClick(dateStr, dayBookings)}
        >
          <div className="calendar-day-header">
            <span className={`day-number ${isToday ? 'today-pill' : ''}`}>{day}</span>
            {dayBookings.length > 0 && (
              <span className="day-count">{dayBookings.length} event{dayBookings.length > 1 ? 's' : ''}</span>
            )}
          </div>

          <div className="calendar-events-container">
            {dayBookings.slice(0, 3).map(b => (
              <div 
                key={b.id} 
                className={`calendar-event-chip ${getStatusClass(b.status)}`}
                onClick={(e) => handleEventClick(e, b)}
                title={`${b.title} (${b.venueName})`}
              >
                <span className="chip-time">{b.wholeDay ? 'All Day' : b.startTime?.substring(0, 5)}</span>
                <span className="chip-title">{b.title}</span>
              </div>
            ))}
            {dayBookings.length > 3 && (
              <button
                type="button"
                className="calendar-more-chip"
                onClick={(e) => handleMoreClick(e, dateStr)}
              >
                +{dayBookings.length - 3} more events
              </button>
            )}
          </div>
          {dayBookings.length > 0 && (
            <div className="mobile-day-indicator">
              <span className="mobile-day-dot" />
              <span>{dayBookings.length}</span>
            </div>
          )}
        </div>
      );
    }

    return (
      <div className="calendar-month-grid">
        <div className="calendar-weekday-header">Sun</div>
        <div className="calendar-weekday-header">Mon</div>
        <div className="calendar-weekday-header">Tue</div>
        <div className="calendar-weekday-header">Wed</div>
        <div className="calendar-weekday-header">Thu</div>
        <div className="calendar-weekday-header">Fri</div>
        <div className="calendar-weekday-header">Sat</div>
        {calendarCells}
      </div>
    );
  };

  return (
    <div className="interactive-calendar-wrapper">
      {/* Calendar Controls & Filters */}
      <div className="calendar-toolbar">
        <div className="toolbar-left">
          <button className="btn btn-secondary btn-sm" onClick={handlePrev}>
            <ChevronLeft size={16} />
          </button>
          <button className="btn btn-secondary btn-sm" onClick={handleNext}>
            <ChevronRight size={16} />
          </button>
          <button className="btn btn-secondary btn-sm" onClick={handleToday}>
            Today
          </button>
          <h2 className="calendar-month-title">
            {monthNames[month]} {year}
          </h2>
        </div>

        <div className="toolbar-filters">
          <select 
            className="form-control form-control-sm"
            value={filterVenueId}
            onChange={(e) => setFilterVenueId(e.target.value)}
          >
            <option value="">All Venues</option>
            {venues.map(v => (
              <option key={v.id} value={v.id}>{v.name}</option>
            ))}
          </select>

          <select 
            className="form-control form-control-sm"
            value={filterDeptId}
            onChange={(e) => setFilterDeptId(e.target.value)}
          >
            <option value="">All Departments</option>
            {departments.map(d => (
              <option key={d.id} value={d.id}>{d.name}</option>
            ))}
          </select>

          <select 
            className="form-control form-control-sm"
            value={filterStatus}
            onChange={(e) => setFilterStatus(e.target.value)}
          >
            <option value="">All Statuses</option>
            <option value="APPROVED">Approved</option>
            <option value="PENDING">Pending Review</option>
            <option value="REJECTED">Rejected</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </div>
      </div>

      {/* Legend & Loading Indicator */}
      <div className="calendar-legend" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <div style={{ display: 'flex', gap: '1rem', flexWrap: 'wrap' }}>
          <span className="legend-item"><span className="legend-dot approved"></span> Approved</span>
          <span className="legend-item"><span className="legend-dot pending"></span> Pending Review</span>
          <span className="legend-item"><span className="legend-dot rejected"></span> Rejected</span>
          <span className="legend-item"><span className="legend-dot cancelled"></span> Cancelled</span>
        </div>
        {isLoading && (
          <span className="calendar-loading-bar" role="status" aria-live="polite">
            Loading month schedule...
          </span>
        )}
      </div>

      {/* Main Grid */}
      {renderMonthView()}

      {/* Shared Day Details Panel */}
      {selectedDayStr && (
        <div className="modal-overlay" onClick={() => setSelectedDayStr(null)}>
          <div className="modal-dialog" style={{ maxWidth: '620px' }} onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <div>
                <h3 className="modal-title">Events on {formatDate(selectedDayStr)}</h3>
                <div style={{ fontSize: '0.8rem', color: 'var(--color-text-muted)', marginTop: '0.15rem' }}>
                  {selectedDayBookings.length} {selectedDayBookings.length === 1 ? 'event' : 'events'} scheduled
                  {selectedDayStr < todayStr ? ' (Past Date — Read Only)' : ''}
                </div>
              </div>
              <button type="button" className="btn-close" onClick={() => setSelectedDayStr(null)} aria-label="Close">
                <X size={18} />
              </button>
            </div>

            <div className="modal-body" style={{ maxHeight: '65vh', overflowY: 'auto' }}>
              {selectedDayBookings.length === 0 ? (
                <div className="empty-state">No events matching the current filters on this date.</div>
              ) : (
                <div className="calendar-day-list">
                  {selectedDayBookings.map((b) => (
                    <button
                      key={b.id}
                      type="button"
                      className="calendar-day-event-row"
                      onClick={() => {
                        setSelectedDayStr(null);
                        setSelectedBooking(b);
                        setShowRejectInput(false);
                        setRejectionReason('');
                      }}
                    >
                      <div className="calendar-day-event-top">
                        <span className="calendar-day-event-title">{b.title}</span>
                        <span className={`status-badge ${b.status?.toLowerCase()}`}>{b.status}</span>
                      </div>
                      <div className="calendar-day-event-meta">
                        <span><Clock size={13} /> {b.wholeDay ? 'Whole Day' : `${b.startTime?.substring(0, 5)} – ${b.endTime?.substring(0, 5)}`}</span>
                        <span><Building2 size={13} /> {b.venueName}</span>
                        {b.departmentName && <span>{b.departmentName}</span>}
                      </div>
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className="modal-footer">
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelectedDayStr(null)}>
                Close
              </button>
              {selectedDayStr >= todayStr && onSelectSlotToBook && (
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  onClick={() => {
                    const d = selectedDayStr;
                    setSelectedDayStr(null);
                    onSelectSlotToBook(d, filterVenueId);
                  }}
                >
                  Book Slot on This Date
                </button>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Booking Details Modal */}
      {selectedBooking && (
        <div className="modal-overlay" onClick={() => setSelectedBooking(null)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                <span className={`status-badge ${selectedBooking.status.toLowerCase()}`}>
                  {selectedBooking.status}
                </span>
                <span className="booking-ref">{selectedBooking.bookingReference}</span>
              </div>
              <button className="btn-close" onClick={() => setSelectedBooking(null)}>
                <X size={18} />
              </button>
            </div>

            <div className="modal-body">
              <h3 style={{ fontSize: '1.25rem', fontWeight: '700', color: 'var(--color-text-main)' }}>
                {selectedBooking.title}
              </h3>

              {selectedBooking.purpose && (
                <p style={{ color: 'var(--color-text-secondary)', fontSize: '0.9rem', lineHeight: '1.4' }}>
                  {selectedBooking.purpose}
                </p>
              )}

              <div className="booking-details-grid" style={{ marginTop: '0.5rem' }}>
                <div className="booking-detail-item">
                  <span className="booking-detail-label">Venue</span>
                  <div className="booking-detail-value">
                    <Building2 size={15} style={{ color: 'var(--color-primary)' }} />
                    <span>{selectedBooking.venueName}</span>
                  </div>
                </div>

                <div className="booking-detail-item">
                  <span className="booking-detail-label">Date & Time</span>
                  <div className="booking-detail-value">
                    <Clock size={15} style={{ color: 'var(--color-accent-terracotta)' }} />
                    <span>
                      {formatBookingSlot(
                        selectedBooking.eventDate,
                        selectedBooking.startTime,
                        selectedBooking.endTime,
                        selectedBooking.wholeDay
                      )}
                    </span>
                  </div>
                </div>

                <div className="booking-detail-item">
                  <span className="booking-detail-label">Department / Cell</span>
                  <div className="booking-detail-value">
                    {selectedBooking.departmentName}
                  </div>
                </div>

                <div className="booking-detail-item">
                  <span className="booking-detail-label">Expected Attendees</span>
                  <div className="booking-detail-value">
                    <Users size={15} />
                    <span>{selectedBooking.attendees} persons</span>
                  </div>
                </div>

                {/* Faculty details (PII redacted by backend for public/non-owners) */}
                <div className="booking-detail-item" style={{ gridColumn: 'span 2' }}>
                  <span className="booking-detail-label">Organising Faculty</span>
                  <div className="booking-detail-value">
                    <UserIcon size={15} />
                    <span>
                      {selectedBooking.userFullName}
                      {selectedBooking.userEmail ? ` (${selectedBooking.userEmail})` : ''}
                      {selectedBooking.userStaffId ? ` • Staff ID: ${selectedBooking.userStaffId}` : ''}
                    </span>
                  </div>
                </div>

                {selectedBooking.equipmentRequirements && (
                  <div className="booking-detail-item" style={{ gridColumn: 'span 2' }}>
                    <span className="booking-detail-label">Equipment Requirements</span>
                    <div style={{ fontSize: '0.875rem', color: 'var(--color-text-secondary)' }}>
                      {selectedBooking.equipmentRequirements}
                    </div>
                  </div>
                )}

                {selectedBooking.rejectionReason && (
                  <div className="alert alert-error" style={{ gridColumn: 'span 2' }}>
                    <AlertCircle size={16} />
                    <span><strong>Rejection Reason:</strong> {selectedBooking.rejectionReason}</span>
                  </div>
                )}
              </div>

              {/* Administrator Actions */}
              {isAdmin && selectedBooking.status === 'PENDING' && (
                <div style={{ marginTop: '1rem', borderTop: '1px solid var(--color-border-light)', paddingTop: '1rem' }}>
                  {showRejectInput ? (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
                      <label className="form-label">Provide Reason for Rejection</label>
                      <input 
                        type="text" 
                        className="form-control"
                        placeholder="e.g. Scheduled college examination or maintenance"
                        value={rejectionReason}
                        onChange={(e) => setRejectionReason(e.target.value)}
                      />
                      <div style={{ display: 'flex', gap: '0.5rem', justifyContent: 'flex-end', marginTop: '0.5rem' }}>
                        <button 
                          className="btn btn-secondary btn-sm"
                          onClick={() => setShowRejectInput(false)}
                        >
                          Cancel
                        </button>
                        <button 
                          className="btn btn-danger btn-sm"
                          onClick={() => {
                            if (onReviewBooking) onReviewBooking(selectedBooking.id, 'REJECTED', rejectionReason);
                            setSelectedBooking(null);
                          }}
                        >
                          Confirm Rejection
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div style={{ display: 'flex', gap: '0.75rem', justifyContent: 'flex-end' }}>
                      <button 
                        className="btn btn-outline-danger btn-sm"
                        onClick={() => setShowRejectInput(true)}
                      >
                        <XCircle size={15} />
                        <span>Reject Request</span>
                      </button>
                      <button 
                        className="btn btn-primary btn-sm"
                        onClick={() => {
                          if (onReviewBooking) onReviewBooking(selectedBooking.id, 'APPROVED');
                          setSelectedBooking(null);
                        }}
                      >
                        <CheckCircle size={15} />
                        <span>Approve Booking</span>
                      </button>
                    </div>
                  )}
                </div>
              )}

              {/* Owner Actions (never shown to unauthenticated visitors or non-owners) */}
              {Boolean(currentUserId && selectedBooking.userId === currentUserId) && !isAdmin &&
                (selectedBooking.status === 'PENDING' || selectedBooking.status === 'APPROVED') && (
                <div style={{ marginTop: '1rem', borderTop: '1px solid var(--color-border-light)', paddingTop: '1rem', display: 'flex', justifyContent: 'flex-end', gap: '0.5rem' }}>
                  {selectedBooking.status === 'PENDING' && onCancelBooking && (
                    <button 
                      className="btn btn-outline-danger btn-sm"
                      onClick={() => {
                        onCancelBooking(selectedBooking.id);
                        setSelectedBooking(null);
                      }}
                    >
                      Cancel My Booking
                    </button>
                  )}
                  {selectedBooking.status === 'APPROVED' && onManageBooking && (
                    <button
                      className="btn btn-primary btn-sm"
                      onClick={() => {
                        onManageBooking(selectedBooking);
                        setSelectedBooking(null);
                      }}
                    >
                      Manage / Request Change
                    </button>
                  )}
                </div>
              )}

              {/* Admin Cancel action */}
              {isAdmin && (selectedBooking.status === 'PENDING' || selectedBooking.status === 'APPROVED') && onCancelBooking && (
                <div style={{ marginTop: '0.75rem', display: 'flex', justifyContent: 'flex-end' }}>
                  <button
                    className="btn btn-outline-danger btn-sm"
                    onClick={() => {
                      onCancelBooking(selectedBooking.id);
                      setSelectedBooking(null);
                    }}
                  >
                    Cancel Booking (Admin)
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
