import React, { useState, useMemo, useRef, useEffect } from 'react';
import { formatBookingSlot, formatDate, formatTime12 } from '../utils/dateFormat';
import UnifiedDatePicker from './UnifiedDatePicker';
import {
  Calendar as CalendarIcon,
  ChevronLeft,
  ChevronRight,
  Clock,
  Users,
  Building2,
  User as UserIcon,
  CheckCircle,
  XCircle,
  AlertCircle,
  LayoutGrid,
  List,
  PlusCircle,
  X
} from 'lucide-react';

export function formatLocalIsoDate(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getCalendarGridRange(date) {
  const y = date.getFullYear();
  const m = date.getMonth();
  const firstOfMonth = new Date(y, m, 1);
  const startOffset = firstOfMonth.getDay();
  const gridStart = new Date(y, m, 1 - startOffset);
  const gridEnd = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + 41);
  return {
    fromDate: formatLocalIsoDate(gridStart),
    toDate: formatLocalIsoDate(gridEnd)
  };
}

function normalizeHms(timeStr) {
  if (!timeStr) return '';
  const parts = String(timeStr).trim().split(':');
  const hh = (parts[0] || '00').padStart(2, '0');
  const mm = (parts[1] || '00').padStart(2, '0');
  const ss = (parts[2] || '00').padStart(2, '0');
  return `${hh}:${mm}:${ss}`;
}

export function getEventLiveState(booking, nowDate) {
  const todayStr = formatLocalIsoDate(nowDate);
  const hh = String(nowDate.getHours()).padStart(2, '0');
  const mm = String(nowDate.getMinutes()).padStart(2, '0');
  const ss = String(nowDate.getSeconds()).padStart(2, '0');
  const nowHms = `${hh}:${mm}:${ss}`;

  if (!booking || booking.status !== 'APPROVED') {
    return { isLive: false, label: 'NOT LIVE', phase: booking?.status || 'NOT_LIVE' };
  }
  if (booking.eventDate !== todayStr) {
    const phase = booking.eventDate > todayStr ? 'UPCOMING' : 'COMPLETED';
    return { isLive: false, label: 'NOT LIVE', phase };
  }
  if (booking.wholeDay) {
    return { isLive: true, label: 'LIVE NOW', phase: 'LIVE' };
  }
  const start = normalizeHms(booking.startTime);
  const end = normalizeHms(booking.endTime);
  if (start && end && nowHms >= start && nowHms < end) {
    return { isLive: true, label: 'LIVE NOW', phase: 'LIVE' };
  }
  const phase = start && nowHms < start ? 'UPCOMING' : 'COMPLETED';
  return { isLive: false, label: 'NOT LIVE', phase };
}

function formatFullWeekdayDate(dateStr) {
  if (!dateStr) return '';
  const [y, m, d] = dateStr.split('-').map(Number);
  if (!y || !m || !d) return formatDate(dateStr);
  const local = new Date(y, m - 1, d);
  const weekday = local.toLocaleDateString('en-US', { weekday: 'long' });
  return `${weekday}, ${formatDate(dateStr)}`;
}

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December'
];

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
  const [now, setNow] = useState(() => new Date());
  const [selectedDateStr, setSelectedDateStr] = useState(() => formatLocalIsoDate(new Date()));
  const [viewMode, setViewMode] = useState('month'); // 'month' | 'list'
  const [selectedBooking, setSelectedBooking] = useState(null);
  const [rejectionReason, setRejectionReason] = useState('');
  const [showRejectInput, setShowRejectInput] = useState(false);

  // Filters
  const [filterVenueId, setFilterVenueId] = useState('');
  const [filterDeptId, setFilterDeptId] = useState('');
  const [filterStatus, setFilterStatus] = useState('');

  // Keep live event indicators fresh
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 30000);
    return () => clearInterval(timer);
  }, []);

  const todayStr = formatLocalIsoDate(now);
  const year = currentDate.getFullYear();
  const month = currentDate.getMonth();

  // Navigation handlers
  const navigateToMonth = (targetDate, nextSelectedDate = null) => {
    const normalized = new Date(targetDate.getFullYear(), targetDate.getMonth(), 1);
    const active = currentDateRef.current;
    const changed =
      normalized.getFullYear() !== active.getFullYear() ||
      normalized.getMonth() !== active.getMonth();

    if (nextSelectedDate) {
      setSelectedDateStr(nextSelectedDate);
    } else if (changed) {
      const targetToday = new Date();
      const isCurrentMonth =
        normalized.getFullYear() === targetToday.getFullYear() &&
        normalized.getMonth() === targetToday.getMonth();
      setSelectedDateStr(isCurrentMonth ? formatLocalIsoDate(targetToday) : formatLocalIsoDate(normalized));
    }

    if (!changed) return;
    currentDateRef.current = normalized;
    setCurrentDate(normalized);
    if (onMonthChange) {
      const { fromDate, toDate } = getCalendarGridRange(normalized);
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
    const targetToday = new Date();
    navigateToMonth(targetToday, formatLocalIsoDate(targetToday));
  };

  const handleDatePickerChange = (val) => {
    if (!val || !/^\d{4}-\d{2}-\d{2}$/.test(val)) return;
    const [y, m, d] = val.split('-').map(Number);
    navigateToMonth(new Date(y, m - 1, d), val);
  };

  // Filter bookings
  const filteredBookings = useMemo(() => bookings.filter(b => {
    if (filterVenueId && b.venueId !== Number(filterVenueId)) return false;
    if (filterDeptId && b.departmentCellId !== Number(filterDeptId)) return false;
    if (filterStatus && b.status !== filterStatus) return false;
    return true;
  }), [bookings, filterVenueId, filterDeptId, filterStatus]);

  // Deduplicated, chronologically sorted map keyed by YYYY-MM-DD
  const bookingsByDate = useMemo(() => {
    const map = new Map();
    const seenIds = new Set();
    for (const b of filteredBookings) {
      if (!b || !b.eventDate) continue;
      if (b.id != null) {
        if (seenIds.has(b.id)) continue;
        seenIds.add(b.id);
      }
      if (!map.has(b.eventDate)) {
        map.set(b.eventDate, []);
      }
      map.get(b.eventDate).push(b);
    }
    for (const list of map.values()) {
      list.sort(
        (a, b) =>
          (a.startTime || '').localeCompare(b.startTime || '') ||
          (a.endTime || '').localeCompare(b.endTime || '') ||
          (a.id || 0) - (b.id || 0)
      );
    }
    return map;
  }, [filteredBookings]);

  const sortedMonthBookings = useMemo(() => {
    const seenIds = new Set();
    const list = [];
    for (const b of filteredBookings) {
      if (!b || !b.eventDate) continue;
      if (b.id != null) {
        if (seenIds.has(b.id)) continue;
        seenIds.add(b.id);
      }
      list.push(b);
    }
    list.sort(
      (a, b) =>
        (a.eventDate || '').localeCompare(b.eventDate || '') ||
        (a.startTime || '').localeCompare(b.startTime || '') ||
        (a.endTime || '').localeCompare(b.endTime || '') ||
        (a.id || 0) - (b.id || 0)
    );
    return list;
  }, [filteredBookings]);

  const selectedDayBookings = useMemo(() => {
    if (!selectedDateStr) return [];
    return bookingsByDate.get(selectedDateStr) || [];
  }, [bookingsByDate, selectedDateStr]);

  // Continuous 6-row (42-cell) calendar grid
  const calendarDays = useMemo(() => {
    const firstOfMonth = new Date(year, month, 1);
    const startOffset = firstOfMonth.getDay();
    const gridStart = new Date(year, month, 1 - startOffset);
    const cells = [];
    for (let i = 0; i < 42; i++) {
      const cellDate = new Date(gridStart.getFullYear(), gridStart.getMonth(), gridStart.getDate() + i);
      const dateStr = formatLocalIsoDate(cellDate);
      cells.push({
        dateStr,
        dayNumber: cellDate.getDate(),
        isCurrentMonth: cellDate.getMonth() === month && cellDate.getFullYear() === year
      });
    }
    return cells;
  }, [year, month]);

  const getStatusClass = (status) => {
    switch (status) {
      case 'APPROVED': return 'status-approved';
      case 'PENDING': return 'status-pending';
      case 'REJECTED': return 'status-rejected';
      case 'CANCELLED': return 'status-cancelled';
      default: return '';
    }
  };

  const openBookingDetails = (booking) => {
    setSelectedBooking(booking);
    setShowRejectInput(false);
    setRejectionReason('');
  };

  const handleEventClick = (e, booking) => {
    e.stopPropagation();
    openBookingDetails(booking);
  };

  const handleDayClick = (dateStr, dayBookings) => {
    const isPast = dateStr < todayStr;
    if (dayBookings.length > 0) {
      setSelectedDateStr(dateStr);
      return;
    }
    if (isPast) return;
    if (onSelectSlotToBook) {
      onSelectSlotToBook(dateStr, filterVenueId);
    }
  };

  const handleMoreClick = (e, dateStr) => {
    e.stopPropagation();
    setSelectedDateStr(dateStr);
  };

  const renderLiveBadge = (booking, compact = false) => {
    const liveState = getEventLiveState(booking, now);
    return (
      <span
        className={`event-live-indicator ${liveState.isLive ? 'is-live' : 'not-live'} ${compact ? 'compact' : ''}`}
      >
        <span className={`event-live-dot ${liveState.isLive ? 'is-live' : 'not-live'}`} />
        <span>{liveState.label}</span>
      </span>
    );
  };

  const renderLifecyclePhaseBadge = (booking) => {
    const liveState = getEventLiveState(booking, now);
    if (booking.status !== 'APPROVED' || liveState.isLive) return null;
    return (
      <span className={`lifecycle-phase-pill ${liveState.phase.toLowerCase()}`}>
        {liveState.phase}
      </span>
    );
  };

  const renderMonthView = () => (
    <div className="calendar-month-grid">
      <div className="calendar-weekday-header">Sun</div>
      <div className="calendar-weekday-header">Mon</div>
      <div className="calendar-weekday-header">Tue</div>
      <div className="calendar-weekday-header">Wed</div>
      <div className="calendar-weekday-header">Thu</div>
      <div className="calendar-weekday-header">Fri</div>
      <div className="calendar-weekday-header">Sat</div>

      {calendarDays.map(({ dateStr, dayNumber, isCurrentMonth }) => {
        const dayBookings = bookingsByDate.get(dateStr) || [];
        const isToday = dateStr === todayStr;
        const isSelected = dateStr === selectedDateStr;
        const isPast = dateStr < todayStr;
        const isInteractive = dayBookings.length > 0 || !isPast;
        const hasLiveEvent = dayBookings.some((b) => getEventLiveState(b, now).isLive);

        const cellClasses = [
          'calendar-day-cell',
          !isCurrentMonth ? 'outside-month' : '',
          isToday ? 'today' : '',
          isSelected ? 'selected' : '',
          isPast ? 'past' : '',
          dayBookings.length > 0 ? 'has-events' : '',
          !isInteractive ? 'non-interactive' : ''
        ]
          .filter(Boolean)
          .join(' ');

        return (
          <div
            key={dateStr}
            className={cellClasses}
            role={isInteractive ? 'button' : undefined}
            tabIndex={isInteractive ? 0 : undefined}
            aria-label={
              dayBookings.length > 0
                ? `${formatDate(dateStr)}, ${dayBookings.length} ${dayBookings.length === 1 ? 'event' : 'events'}${hasLiveEvent ? ', live event active' : ''}`
                : `${formatDate(dateStr)}${isPast ? ', past date' : ', available for booking'}`
            }
            onClick={() => handleDayClick(dateStr, dayBookings)}
            onKeyDown={(e) => {
              if (!isInteractive) return;
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                handleDayClick(dateStr, dayBookings);
              }
            }}
          >
            <div className="calendar-day-header">
              <span className={`day-number ${isToday ? 'today-pill' : ''}`}>
                {dayNumber}
              </span>
              {hasLiveEvent && (
                <span className="calendar-live-pill" title="Approved event currently in progress">
                  <span className="event-live-dot is-live" />
                  <span>LIVE</span>
                </span>
              )}
            </div>

            {dayBookings.length > 0 && (
              <>
                <div className="calendar-events-container">
                  {dayBookings.slice(0, 2).map((b) => {
                    const isLive = getEventLiveState(b, now).isLive;
                    return (
                      <div
                        key={b.id}
                        className={`calendar-event-chip ${getStatusClass(b.status)}`}
                        onClick={(e) => handleEventClick(e, b)}
                        title={`${b.title} (${b.venueName})`}
                      >
                        {isLive && <span className="event-live-dot is-live chip-live-dot" />}
                        <span className="chip-time">{b.wholeDay ? 'All Day' : formatTime12(b.startTime)}</span>
                        <span className="chip-title">{b.title}</span>
                      </div>
                    );
                  })}
                  {dayBookings.length > 2 && (
                    <button
                      type="button"
                      className="calendar-more-chip"
                      onClick={(e) => handleMoreClick(e, dateStr)}
                    >
                      +{dayBookings.length - 2} more
                    </button>
                  )}
                </div>

                <div className="mobile-day-indicator">
                  {hasLiveEvent && <span className="event-live-dot is-live" />}
                  <span>{dayBookings.length}</span>
                </div>
              </>
            )}
          </div>
        );
      })}
    </div>
  );

  const renderListView = () => (
    <div className="calendar-list-view">
      {sortedMonthBookings.length === 0 ? (
        <div className="empty-state">
          <CalendarIcon size={36} className="empty-state-icon" />
          <h3 className="empty-state-title">No Scheduled Events</h3>
          <p className="empty-state-desc">
            No bookings matched your current filters for {MONTH_NAMES[month]} {year}.
          </p>
        </div>
      ) : (
        <div className="calendar-list-items">
          {sortedMonthBookings.map((b) => (
            <button
              key={b.id}
              type="button"
              className={`calendar-day-event-row ${getStatusClass(b.status)} ${b.eventDate === selectedDateStr ? 'is-selected-day-row' : ''}`}
              onClick={() => openBookingDetails(b)}
            >
              <div className="calendar-day-event-top">
                <span className="calendar-day-event-title">{b.title}</span>
                <div className="calendar-day-event-badges">
                  {renderLiveBadge(b, true)}
                  {renderLifecyclePhaseBadge(b)}
                  <span className={`status-badge ${b.status?.toLowerCase()}`}>{b.status}</span>
                </div>
              </div>
              <div className="calendar-day-event-meta">
                <span><CalendarIcon size={13} /> {formatDate(b.eventDate)}</span>
                <span><Clock size={13} /> {b.wholeDay ? 'Whole Day' : `${formatTime12(b.startTime)} – ${formatTime12(b.endTime)}`}</span>
                <span><Building2 size={13} /> {b.venueName}</span>
                {b.departmentName && <span>{b.departmentName}</span>}
              </div>
            </button>
          ))}
        </div>
      )}
    </div>
  );

  return (
    <div className="interactive-calendar-wrapper">
      {/* Top Bar: Compact Date Navigation + Monthly/List Switcher */}
      <div className="calendar-toolbar">
        <div className="toolbar-left">
          <div className="calendar-nav-group">
            <button
              type="button"
              className="btn btn-secondary btn-sm calendar-arrow-btn"
              onClick={handlePrev}
              aria-label="Previous month"
              title="Previous month"
            >
              <ChevronLeft size={16} />
            </button>

            <UnifiedDatePicker
              compact
              value={selectedDateStr}
              onChange={handleDatePickerChange}
              ariaLabel="Select calendar date"
            />

            <button
              type="button"
              className="btn btn-secondary btn-sm calendar-arrow-btn"
              onClick={handleNext}
              aria-label="Next month"
              title="Next month"
            >
              <ChevronRight size={16} />
            </button>
          </div>

          <button
            type="button"
            className="btn btn-secondary btn-sm calendar-today-btn"
            onClick={handleToday}
          >
            Today
          </button>

          <h2 className="calendar-month-title">
            {MONTH_NAMES[month]} {year}
          </h2>
        </div>

        <div className="calendar-view-toggle" role="tablist" aria-label="Calendar view mode">
          <button
            type="button"
            role="tab"
            aria-selected={viewMode === 'month'}
            className={`calendar-view-btn ${viewMode === 'month' ? 'active' : ''}`}
            onClick={() => setViewMode('month')}
          >
            <LayoutGrid size={14} />
            <span>Monthly View</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={viewMode === 'list'}
            className={`calendar-view-btn ${viewMode === 'list' ? 'active' : ''}`}
            onClick={() => setViewMode('list')}
          >
            <List size={14} />
            <span>List View</span>
          </button>
        </div>
      </div>

      {/* Filters in a Single Horizontal Row */}
      <div className="calendar-filters-row">
        <select
          className="form-control form-control-sm"
          aria-label="Filter by venue"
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
          aria-label="Filter by department"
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
          aria-label="Filter by status"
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

      {/* Booking Status Legend & Live Activity Indicator */}
      <div className="calendar-legend" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <div className="calendar-legend-groups">
          <div className="calendar-legend-group" role="group" aria-label="Booking status quick filters">
            <span className="legend-group-label">Status</span>
            {[
              { key: 'APPROVED', label: 'Approved', dotClass: 'approved' },
              { key: 'PENDING', label: 'Pending Review', dotClass: 'pending' },
              { key: 'REJECTED', label: 'Rejected', dotClass: 'rejected' },
              { key: 'CANCELLED', label: 'Cancelled', dotClass: 'cancelled' }
            ].map((item) => {
              const active = filterStatus === item.key;
              return (
                <button
                  key={item.key}
                  type="button"
                  aria-pressed={active}
                  title={active ? `Clear ${item.label} filter` : `Filter by ${item.label}`}
                  className={`legend-item legend-pill ${item.dotClass} ${active ? 'active' : ''}`}
                  onClick={() => setFilterStatus((prev) => (prev === item.key ? '' : item.key))}
                >
                  <span className={`legend-dot ${item.dotClass}`}></span>
                  <span>{item.label}</span>
                </button>
              );
            })}
          </div>

          <span className="calendar-legend-divider" aria-hidden="true" />

          <div className="calendar-legend-group" aria-label="Live event indicators">
            <span className="legend-group-label">Timing</span>
            <span className="event-live-indicator is-live compact">
              <span className="event-live-dot is-live"></span>
              <span>Live Now</span>
            </span>
            <span className="event-live-indicator not-live compact">
              <span className="event-live-dot not-live"></span>
              <span>Not Live</span>
            </span>
          </div>
        </div>
        {isLoading && (
          <span className="calendar-loading-bar" role="status" aria-live="polite">
            Loading month schedule...
          </span>
        )}
      </div>

      {/* Split Workspace: Calendar Left + Selected-Day Panel Right */}
      <div className="calendar-split-layout">
        <div className="calendar-main-pane">
          {viewMode === 'month' ? renderMonthView() : renderListView()}
        </div>

        <aside className="calendar-details-sidebar" aria-label="Selected day event details">
          <div className="calendar-sidebar-header">
            <h3 className="calendar-sidebar-date">{formatFullWeekdayDate(selectedDateStr)}</h3>
            <p className="calendar-sidebar-count">
              {selectedDayBookings.length} {selectedDayBookings.length === 1 ? 'event' : 'events'} scheduled
              {selectedDateStr < todayStr ? ' • Past Date (Read Only)' : ''}
            </p>
          </div>

          <div className="calendar-sidebar-body">
            {selectedDayBookings.length === 0 ? (
              <div className="calendar-sidebar-empty">
                <CalendarIcon size={28} style={{ color: 'var(--color-text-muted)' }} />
                <p>No scheduled bookings match the current filters on this date.</p>
                {selectedDateStr >= todayStr && onSelectSlotToBook && (
                  <button
                    type="button"
                    className="btn btn-primary btn-sm"
                    onClick={() => onSelectSlotToBook(selectedDateStr, filterVenueId)}
                  >
                    <PlusCircle size={14} />
                    <span>Book Slot on This Date</span>
                  </button>
                )}
              </div>
            ) : (
              <div className="calendar-sidebar-events">
                {selectedDayBookings.map((b) => (
                  <button
                    key={b.id}
                    type="button"
                    className={`calendar-day-event-row ${getStatusClass(b.status)}`}
                    onClick={() => openBookingDetails(b)}
                  >
                    <div className="calendar-day-event-top">
                      <span className="calendar-day-event-title">{b.title}</span>
                      <div className="calendar-day-event-badges">
                        {renderLiveBadge(b, true)}
                        {renderLifecyclePhaseBadge(b)}
                        <span className={`status-badge ${b.status?.toLowerCase()}`}>{b.status}</span>
                      </div>
                    </div>
                    <div className="calendar-day-event-meta">
                      <span><Clock size={13} /> {b.wholeDay ? 'Whole Day' : `${formatTime12(b.startTime)} – ${formatTime12(b.endTime)}`}</span>
                      <span><Building2 size={13} /> {b.venueName}</span>
                      {b.departmentName && <span>{b.departmentName}</span>}
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          {selectedDayBookings.length > 0 && selectedDateStr >= todayStr && onSelectSlotToBook && (
            <div className="calendar-sidebar-footer">
              <button
                type="button"
                className="btn btn-primary btn-sm"
                style={{ width: '100%' }}
                onClick={() => onSelectSlotToBook(selectedDateStr, filterVenueId)}
              >
                <PlusCircle size={14} />
                <span>Book Slot on This Date</span>
              </button>
            </div>
          )}
        </aside>
      </div>

      {/* Booking Details Modal */}
      {selectedBooking && (
        <div className="modal-overlay" onClick={() => setSelectedBooking(null)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                <span className={`status-badge ${selectedBooking.status.toLowerCase()}`}>
                  {selectedBooking.status}
                </span>
                {renderLiveBadge(selectedBooking)}
                {renderLifecyclePhaseBadge(selectedBooking)}
                <span className="booking-ref">{selectedBooking.bookingReference}</span>
              </div>
              <button className="btn-close" onClick={() => setSelectedBooking(null)} aria-label="Close">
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
