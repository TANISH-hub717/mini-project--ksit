import React, { useState, useEffect, useMemo, useCallback } from 'react';
import { useLocation, Link } from 'react-router-dom';
import { api } from '../services/api';
import InlineDepartmentModal from '../components/InlineDepartmentModal';
import TimeSlotPicker from '../components/TimeSlotPicker';
import UnifiedDatePicker from '../components/UnifiedDatePicker';
import FormFieldLabel from '../components/FormFieldLabel';
import { useFormEnterNavigation } from '../utils/formNavigation';
import VenueImageGallery from '../components/VenueImageGallery';
import { formatBookingSlot, formatDate, formatTime12 } from '../utils/dateFormat';
import campusImg from '../assets/ksit/Slide1.jpg';
import {
  Building2,
  Clock,
  Users,
  MapPin,
  CheckCircle2,
  AlertCircle,
  Plus,
  Sparkles,
  FileText
} from 'lucide-react';

function getTodayIsoString() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

function getTomorrowIsoString() {
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  return `${tomorrow.getFullYear()}-${String(tomorrow.getMonth() + 1).padStart(2, '0')}-${String(tomorrow.getDate()).padStart(2, '0')}`;
}

export default function BookVenuePage() {
  const location = useLocation();

  const minDate = useMemo(() => getTodayIsoString(), []);
  const defaultDate = useMemo(() => {
    const passed = location.state?.eventDate;
    return passed && passed >= minDate ? passed : getTomorrowIsoString();
  }, [location.state?.eventDate, minDate]);
  const initialVenueId = location.state?.preselectedVenueId ? String(location.state.preselectedVenueId) : '';

  const [venues, setVenues] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loadingInitial, setLoadingInitial] = useState(true);

  // Form Fields
  const [venueId, setVenueId] = useState(initialVenueId);
  const [departmentCellId, setDepartmentCellId] = useState('');
  const [title, setTitle] = useState('');
  const [purpose, setPurpose] = useState('');
  const [eventDate, setEventDate] = useState(defaultDate);
  const [wholeDay, setWholeDay] = useState(false);
  const { formRef, handleKeyDown, focusFirstInvalid } = useFormEnterNavigation();
  const [startTime, setStartTime] = useState('');
  const [endTime, setEndTime] = useState('');
  const [attendees, setAttendees] = useState('');
  const [equipmentRequirements, setEquipmentRequirements] = useState('');


  // Modals & UI States
  const [showDeptModal, setShowDeptModal] = useState(false);
  const [checkingAvailability, setCheckingAvailability] = useState(false);
  const [availabilityResult, setAvailabilityResult] = useState(null);
  const [checkedSignature, setCheckedSignature] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [bookingSuccess, setBookingSuccess] = useState(null);
  const [selectedVenueMedia, setSelectedVenueMedia] = useState([]);

  // Load venues and departments
  const loadInitialData = useCallback(async () => {
    try {
      const [venueRes, deptRes] = await Promise.all([
        api.getVenues(),
        api.getDepartments()
      ]);

      if (venueRes.success && venueRes.data) {
        setVenues(venueRes.data);
        if (venueRes.data.length > 0 && initialVenueId) {
          const valid = venueRes.data.some((v) => String(v.id) === String(initialVenueId));
          setVenueId(valid ? String(initialVenueId) : '');
        }
      }

      if (deptRes.success && deptRes.data) {
        setDepartments(deptRes.data);
      }
    } catch (err) {
      console.warn('Initialization error:', err.message);
    } finally {
      setLoadingInitial(false);
    }
  }, [initialVenueId]);

  useEffect(() => {
    loadInitialData();
  }, [loadInitialData]);

  const selectedVenue = venues.find(v => String(v.id) === String(venueId));

  useEffect(() => {
    if (!venueId) {
      setSelectedVenueMedia([]);
      return;
    }
    let active = true;
    api.getVenueMedia(venueId)
      .then((res) => { if (active) setSelectedVenueMedia(res.data || []); })
      .catch(() => { if (active) setSelectedVenueMedia([]); });
    return () => { active = false; };
  }, [venueId]);

  const buildSlotSignature = () =>
    `${venueId}|${eventDate}|${wholeDay}|${wholeDay ? 'WHOLE' : `${startTime}-${endTime}`}`;

  const toMinutes = (hhmm) => {
    if (!hhmm || hhmm.length < 5) return null;
    const [h, m] = hhmm.split(':').map(Number);
    return Number.isNaN(h) || Number.isNaN(m) ? null : h * 60 + m;
  };

  const handleVenueChange = (e) => {
    setVenueId(e.target.value);
    setAvailabilityResult(null);
    setCheckedSignature('');
  };

  const handleDateChange = (e) => {
    setEventDate(e.target.value);
    setAvailabilityResult(null);
    setCheckedSignature('');
  };

  const handleStartTimeChange = (val) => {
    setStartTime(val);
    setAvailabilityResult(null);
    setCheckedSignature('');
  };

  const handleEndTimeChange = (val) => {
    setEndTime(val);
    setAvailabilityResult(null);
    setCheckedSignature('');
  };

  const handleDurationModeChange = (isWhole) => {
    setWholeDay(isWhole);
    setAvailabilityResult(null);
    setCheckedSignature('');
    setError('');
    if (isWhole && eventDate <= minDate) {
      setEventDate(getTomorrowIsoString());
    }
  };

  const handleCheckAvailability = async () => {
    if (!venueId) {
      setError('Please select a venue first.');
      return;
    }
    if (!eventDate) {
      setError('Please select an event date.');
      return;
    }
    if (wholeDay) {
      if (eventDate <= minDate) {
        setError('Whole Day bookings are only permitted for future dates.');
        return;
      }
    } else {
      const startInput = document.getElementById('booking-start-time');
      const endInput = document.getElementById('booking-end-time');
      if (startInput?.validationMessage) {
        setError(startInput.validationMessage);
        startInput.focus();
        return;
      }
      if (endInput?.validationMessage) {
        setError(endInput.validationMessage);
        endInput.focus();
        return;
      }
      if (!startTime || !endTime) {
        setError('Please select both start and end times in valid hh:mm AM/PM format.');
        return;
      }
      const startMins = toMinutes(startTime);
      const endMins = toMinutes(endTime);
      if (startMins == null || endMins == null || startMins >= endMins) {
        setError('Start time must be strictly before end time.');
        return;
      }
      if (endMins - startMins < 15) {
        setError('Booking duration must be at least 15 minutes.');
        return;
      }
    }

    setError('');
    setCheckingAvailability(true);
    const sigAtCheck = buildSlotSignature();
    try {
      const payload = {
        venueId: Number(venueId),
        eventDate,
        wholeDay
      };
      if (!wholeDay) {
        payload.startTime = startTime.length === 5 ? `${startTime}:00` : startTime;
        payload.endTime = endTime.length === 5 ? `${endTime}:00` : endTime;
      }

      const res = await api.checkAvailability(payload);

      if (res.success && res.data) {
        setAvailabilityResult(res.data);
        setCheckedSignature(sigAtCheck);
      }
    } catch (err) {
      setError(err.message || 'Availability check failed.');
    } finally {
      setCheckingAvailability(false);
    }
  };

  const handleDepartmentCreated = (newDept) => {
    setDepartments(prev => [...prev, newDept]);
    setDepartmentCellId(String(newDept.id));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!venueId) {
      setError('Please choose a venue.');
      focusFirstInvalid();
      return;
    }

    if (!departmentCellId) {
      setError('Please select a sponsoring department or student club.');
      focusFirstInvalid();
      return;
    }

    if (!title.trim()) {
      setError('Please enter an event title.');
      focusFirstInvalid();
      return;
    }

    if (wholeDay) {
      if (!eventDate || eventDate <= minDate) {
        setError('Whole Day bookings are only permitted for future dates.');
        focusFirstInvalid();
        return;
      }
    } else {
      const startInput = document.getElementById('booking-start-time');
      const endInput = document.getElementById('booking-end-time');
      if (startInput?.validationMessage) {
        setError(startInput.validationMessage);
        startInput.focus();
        return;
      }
      if (endInput?.validationMessage) {
        setError(endInput.validationMessage);
        endInput.focus();
        return;
      }
      if (!startTime || !endTime) {
        setError('Please select both start and end times in valid hh:mm AM/PM format.');
        focusFirstInvalid();
        return;
      }
      const startMins = toMinutes(startTime);
      const endMins = toMinutes(endTime);
      if (startMins == null || endMins == null || startMins >= endMins) {
        setError('Start time must be before end time.');
        focusFirstInvalid();
        return;
      }
      if (endMins - startMins < 15) {
        setError('Booking duration must be at least 15 minutes.');
        focusFirstInvalid();
        return;
      }
    }

    if (!availabilityResult || checkedSignature !== buildSlotSignature()) {
      setError('Please click Check Live Availability after selecting or modifying the venue, date, or time slot.');
      return;
    }

    if (!availabilityResult.available) {
      setError(availabilityResult.message || 'The selected venue and time slot is unavailable.');
      return;
    }

    if (selectedVenue && Number(attendees) > selectedVenue.capacity) {
      setError(`Attendees (${attendees}) cannot exceed venue capacity (${selectedVenue.capacity}).`);
      focusFirstInvalid();
      return;
    }

    setSubmitting(true);
    try {
      const payload = {
        venueId: Number(venueId),
        departmentCellId: Number(departmentCellId),
        title: title.trim(),
        purpose: purpose.trim() || null,
        eventDate,
        wholeDay,
        attendees: Number(attendees),
        equipmentRequirements: equipmentRequirements.trim() || null
      };
      if (!wholeDay) {
        payload.startTime = startTime.length === 5 ? `${startTime}:00` : startTime;
        payload.endTime = endTime.length === 5 ? `${endTime}:00` : endTime;
      }

      const res = await api.createBooking(payload);
      if (res.success && res.data) {
        setBookingSuccess(res.data);
      } else {
        setError(res.message || 'Failed to submit booking request.');
      }
    } catch (err) {
      setError(err.message || 'Submission failed. The slot may have been reserved by another user.');
    } finally {
      setSubmitting(false);
    }
  };

  if (loadingInitial) {
    return (
      <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '60vh' }}>
        <p style={{ color: 'var(--color-text-muted)' }}>Loading booking system parameters...</p>
      </div>
    );
  }

  if (venues.length === 0) {
    return (
      <div className="empty-state">
        <Building2 className="empty-state-icon" />
        <h3 className="empty-state-title">No Venues Available</h3>
        <p className="empty-state-desc">
          No campus venues are currently registered or active in the database. Please contact a campus administrator to configure facilities.
        </p>
        <Link to="/dashboard" className="btn btn-secondary">
          Return to Dashboard
        </Link>
      </div>
    );
  }

  // Success view
  if (bookingSuccess) {
    return (
      <div className="booking-success-container">
        <div className="booking-success-card">
          <div className="success-icon-badge">
            <CheckCircle2 size={44} />
          </div>
          <h2 style={{ fontSize: '1.6rem', fontWeight: 700, color: 'var(--color-text-main)' }}>
            Reservation Request Submitted!
          </h2>
          <p style={{ color: 'var(--color-text-secondary)', marginTop: '0.25rem', marginBottom: '1.5rem' }}>
            Your request has been registered and is pending administrative review.
          </p>

          <div className="success-reference-box">
            <span style={{ fontSize: '0.8rem', color: 'var(--color-text-muted)', textTransform: 'uppercase', letterSpacing: '0.05em' }}>
              Booking Reference
            </span>
            <div style={{ fontSize: '1.4rem', fontWeight: 700, color: 'var(--color-primary)', letterSpacing: '0.05em', marginTop: '0.25rem' }}>
              {bookingSuccess.bookingReference}
            </div>
          </div>

          <div className="booking-summary-table" style={{ margin: '1.5rem 0', textAlign: 'left' }}>
            <div className="summary-row">
              <span className="summary-label">Venue</span>
              <span className="summary-val">{bookingSuccess.venueName}</span>
            </div>
            <div className="summary-row">
              <span className="summary-label">Event Title</span>
              <span className="summary-val">{bookingSuccess.title}</span>
            </div>
            <div className="summary-row">
              <span className="summary-label">Date & Time</span>
              <span className="summary-val">
                {formatBookingSlot(
                  bookingSuccess.eventDate,
                  bookingSuccess.startTime,
                  bookingSuccess.endTime,
                  bookingSuccess.wholeDay
                )}
              </span>
            </div>
            <div className="summary-row">
              <span className="summary-label">Sponsoring Body</span>
              <span className="summary-val">{bookingSuccess.departmentName}</span>
            </div>
            <div className="summary-row">
              <span className="summary-label">Status</span>
              <span className="summary-val">
                <span className="status-badge" style={{ backgroundColor: '#FEF3C7', color: '#92400E' }}>
                  {bookingSuccess.status}
                </span>
              </span>
            </div>
          </div>

          <div style={{ display: 'flex', gap: '1rem', justifyContent: 'center' }}>
            <Link to="/bookings" className="btn btn-primary">
              View in My Bookings
            </Link>
            <button
              className="btn btn-secondary"
              onClick={() => {
                setBookingSuccess(null);
                setTitle('');
                setPurpose('');
                setEquipmentRequirements('');
              }}
            >
              Book Another Venue
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="book-venue-page">
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.35rem' }}>
          <span className="role-tag user" style={{ background: 'var(--color-primary-light)', color: 'var(--color-ksit-navy)', fontWeight: 700 }}>
            KSIT FACULTY REQUISITION
          </span>
        </div>
        <h1 className="page-title">Reserve Campus Facility</h1>
        <p className="page-subtitle">
          Submit an official reservation request for academic auditoriums, seminar halls, conference halls, and laboratories at K.S. Institute of Technology.
        </p>
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1.5rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit} className="book-venue-layout">
        {/* Left Column: Form Details */}
        <div className="book-venue-main">
          {/* Section 1: Venue & Sponsoring Department */}
          <div className="form-card">
            <h3 className="form-card-title">1. Facility & Sponsoring Entity</h3>

            <div className="form-grid-2">
              <div className="form-group">
                <FormFieldLabel required>Select Facility / Venue</FormFieldLabel>
                <select
                  className="form-control"
                  value={venueId}
                  onChange={handleVenueChange}
                  required
                >
                  <option value="">Select a venue</option>
                  {venues.map(v => (
                    <option key={v.id} value={v.id}>
                      {v.name} ({v.type.replace('_', ' ')} • {v.capacity} seats)
                    </option>
                  ))}
                </select>
              </div>

              <div className="form-group">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <FormFieldLabel required>Department / Society / Cell</FormFieldLabel>
                  <button
                    type="button"
                    onClick={() => setShowDeptModal(true)}
                    style={{ background: 'none', border: 'none', color: 'var(--color-primary)', fontSize: '0.75rem', fontWeight: 600, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.2rem' }}
                  >
                    <Plus size={12} />
                    <span>Add New</span>
                  </button>
                </div>
                <select
                  className="form-control"
                  value={departmentCellId}
                  onChange={(e) => setDepartmentCellId(e.target.value)}
                  required
                >
                  <option value="">Select a department</option>
                  {departments.map(d => (
                    <option key={d.id} value={d.id}>
                      {d.name} {d.code ? `(${d.code})` : ''}
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </div>

          {/* Section 2: Date, Time & Availability Check */}
          <div className="form-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1rem' }}>
              <h3 className="form-card-title" style={{ margin: 0 }}>2. Schedule & Slot Verification</h3>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={handleCheckAvailability}
                disabled={checkingAvailability}
              >
                <Clock size={14} />
                <span>{checkingAvailability ? 'Checking...' : 'Check Live Availability'}</span>
              </button>
            </div>

            <div className="duration-mode-row">
              <span className="form-label" style={{ marginBottom: 0 }}>Booking Duration *</span>
              <div className="duration-toggle-group" role="radiogroup" aria-label="Booking Duration">
                <button
                  type="button"
                  className={`duration-toggle-btn ${!wholeDay ? 'active' : ''}`}
                  onClick={() => handleDurationModeChange(false)}
                >
                  Specific Time
                </button>
                <button
                  type="button"
                  className={`duration-toggle-btn ${wholeDay ? 'active' : ''}`}
                  onClick={() => handleDurationModeChange(true)}
                >
                  Whole Day
                </button>
              </div>
            </div>

            <div className={wholeDay ? 'form-grid-2' : 'form-grid-3'}>
              <div className="form-group">
                <FormFieldLabel htmlFor="booking-event-date" required>Event Date</FormFieldLabel>
                <UnifiedDatePicker
                  id="booking-event-date"
                  value={eventDate}
                  min={wholeDay ? getTomorrowIsoString() : minDate}
                  onChange={(val) => handleDateChange({ target: { value: val } })}
                  ariaLabel="Event Date"
                  required
                />
              </div>

              {wholeDay ? (
                <div className="form-group" style={{ display: 'flex', alignItems: 'flex-end' }}>
                  <div className="whole-day-info-pill">
                    Reserves the selected venue for the entire date (12:00 AM – 11:59 PM).
                  </div>
                </div>
              ) : (
                <>
                  <div className="form-group">
                    <FormFieldLabel htmlFor="booking-start-time" required>Start Time</FormFieldLabel>
                    <TimeSlotPicker
                      id="booking-start-time"
                      value={startTime}
                      onChange={handleStartTimeChange}
                      placeholder="hh:mm AM/PM"
                      required
                    />
                  </div>

                  <div className="form-group">
                    <FormFieldLabel htmlFor="booking-end-time" required>End Time</FormFieldLabel>
                    <TimeSlotPicker
                      id="booking-end-time"
                      value={endTime}
                      onChange={handleEndTimeChange}
                      minTime={startTime || null}
                      placeholder="hh:mm AM/PM"
                      required
                    />
                  </div>
                </>
              )}
            </div>

            {/* Live Availability Check Alert */}
            {availabilityResult && (
              <div style={{ marginTop: '1rem' }}>
                {availabilityResult.available ? (
                  <div className="alert alert-success">
                    <CheckCircle2 size={18} />
                    <div>
                      <strong>Slot Available:</strong>{' '}
                      {availabilityResult.message || 'No conflicting bookings found for this venue and time interval.'}
                    </div>
                  </div>
                ) : (
                  <div className="alert alert-error">
                    <AlertCircle size={18} />
                    <div>
                      <strong>Slot Unavailable:</strong>{' '}
                      {availabilityResult.message || 'Another event is already scheduled during this interval.'}
                      {availabilityResult.earliestAvailableStartTime && (
                        <div style={{ marginTop: '0.3rem', fontSize: '0.82rem', fontWeight: 600 }}>
                          Earliest available start time: {formatTime12(String(availabilityResult.earliestAvailableStartTime))}
                        </div>
                      )}
                      {Array.isArray(availabilityResult.bookedSlots) && availabilityResult.bookedSlots.length > 0 && (
                        <div style={{ marginTop: '0.35rem', fontSize: '0.78rem', opacity: 0.92 }}>
                          Scheduled on {formatDate(availabilityResult.eventDate)} (30-min buffer applies before &amp; after):{' '}
                          {availabilityResult.bookedSlots
                            .map((s) => `${formatTime12(String(s.startTime))}–${formatTime12(String(s.endTime))}`)
                            .join(', ')}
                        </div>
                      )}
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Section 3: Event Specifications & Needs */}
          <div className="form-card">
            <h3 className="form-card-title">3. Event Specifications & Technical Needs</h3>

            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <FormFieldLabel required>Event Title / Purpose</FormFieldLabel>
              <input
                type="text"
                className="form-control"
                placeholder="Title of the event"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                required
              />
            </div>

            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <FormFieldLabel optional>Brief Description & Objective</FormFieldLabel>
              <textarea
                className="form-control"
                rows="3"
                placeholder="Briefly describe the event agenda or objectives..."
                value={purpose}
                onChange={(e) => setPurpose(e.target.value)}
              />
            </div>

            <div className="form-grid-2">
              <div className="form-group">
                <FormFieldLabel required>Expected Attendees</FormFieldLabel>
                <input
                  type="number"
                  className="form-control"
                  min="1"
                  max={selectedVenue?.capacity || 2000}
                  value={attendees}
                  onChange={(e) => setAttendees(e.target.value)}
                  required
                />
                {selectedVenue && (
                  <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)', marginTop: '0.2rem' }}>
                    Venue capacity: {selectedVenue.capacity} seats
                  </span>
                )}
              </div>

              <div className="form-group">
                <FormFieldLabel optional>Audio / Visual / Technical Equipment</FormFieldLabel>
                <input
                  type="text"
                  className="form-control"
                  value={equipmentRequirements}
                  onChange={(e) => setEquipmentRequirements(e.target.value)}
                />
              </div>
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '1rem', marginTop: '1rem' }}>
            <Link to="/dashboard" className="btn btn-secondary">
              Cancel
            </Link>
            <button
              type="submit"
              className="btn btn-primary"
              disabled={submitting || (availabilityResult && !availabilityResult.available)}
            >
              <Sparkles size={16} />
              <span>{submitting ? 'Submitting Request...' : 'Submit Booking Request'}</span>
            </button>
          </div>
        </div>

        {/* Right Column: Venue Preview Summary Card */}
        {selectedVenue && (
          <div className="book-venue-sidebar">
            <div className="venue-preview-sticky">
              <h3 style={{ fontSize: '1.05rem', fontWeight: 700, marginBottom: '0.75rem' }}>
                Selected Facility
              </h3>

              <div style={{ marginBottom: '0.75rem' }}>
                <VenueImageGallery
                  images={selectedVenueMedia.filter((m) => m.mediaType === 'IMAGE')}
                  panorama={selectedVenueMedia.find((m) => m.mediaType === 'PANORAMA') || null}
                  fallbackImage={campusImg}
                  venueName={selectedVenue.name}
                  compact={true}
                />
              </div>

              <div style={{ marginTop: '0.75rem' }}>
                <h4 style={{ fontSize: '1.1rem', fontWeight: 700 }}>{selectedVenue.name}</h4>
                <div style={{ display: 'flex', flexDirection: 'column', gap: '0.35rem', marginTop: '0.5rem', fontSize: '0.85rem', color: 'var(--color-text-secondary)' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
                    <MapPin size={14} style={{ color: 'var(--color-primary)' }} />
                    <span>{selectedVenue.location || `${selectedVenue.building || ''}, ${selectedVenue.floor || ''}`}</span>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
                    <Users size={14} style={{ color: 'var(--color-accent-terracotta)' }} />
                    <span>Capacity: {selectedVenue.capacity} seats</span>
                  </div>
                </div>

                {(selectedVenue.amenities || selectedVenue.equipment) && (
                  <div style={{ marginTop: '0.75rem' }}>
                    <span style={{ fontSize: '0.75rem', fontWeight: 600, color: 'var(--color-text-muted)', textTransform: 'uppercase' }}>
                      Standard Amenities
                    </span>
                    <div className="amenities-chips" style={{ marginTop: '0.35rem' }}>
                      {(selectedVenue.amenities || selectedVenue.equipment).split(',').map((a, i) => (
                        <span key={i} className="amenity-chip">{a.trim()}</span>
                      ))}
                    </div>
                  </div>
                )}

                {selectedVenue.bookingInstructions && selectedVenue.bookingInstructions.trim() && (
                  <div className="booking-sidebar-instructions">
                    <div className="booking-sidebar-instructions-title">
                      <FileText size={14} />
                      <span>Booking Instructions</span>
                    </div>
                    <p>{selectedVenue.bookingInstructions}</p>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </form>

      <InlineDepartmentModal
        isOpen={showDeptModal}
        onClose={() => setShowDeptModal(false)}
        onCreated={handleDepartmentCreated}
      />
    </div>
  );
}
