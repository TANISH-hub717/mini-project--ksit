import React, { useState, useEffect, useRef, useCallback } from 'react';
import { api } from '../../services/api';
import InteractiveCalendar from '../../components/InteractiveCalendar';
import { AlertCircle } from 'lucide-react';

function getInitialMonthRange() {
  const now = new Date();
  const y = now.getFullYear();
  const m = now.getMonth();
  const pad = (n) => String(n).padStart(2, '0');
  const lastDay = new Date(y, m + 1, 0).getDate();
  return {
    fromDate: `${y}-${pad(m + 1)}-01`,
    toDate: `${y}-${pad(m + 1)}-${pad(lastDay)}`
  };
}

export default function AdminCalendarPage() {
  const [bookings, setBookings] = useState([]);
  const [venues, setVenues] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [monthLoading, setMonthLoading] = useState(false);
  const [error, setError] = useState('');

  const activeRangeRef = useRef(getInitialMonthRange());
  const requestIdRef = useRef(0);

  const fetchMonthBookings = useCallback(async (fromDate, toDate) => {
    const reqId = ++requestIdRef.current;
    activeRangeRef.current = { fromDate, toDate };
    setMonthLoading(true);
    setError('');
    try {
      const bookingsRes = await api.getCalendarBookings({ fromDate, toDate });
      if (reqId === requestIdRef.current && bookingsRes.success && bookingsRes.data) {
        setBookings(bookingsRes.data);
      }
    } catch (err) {
      if (reqId === requestIdRef.current) {
        setError(err.message || 'Failed to load master campus calendar.');
      }
    } finally {
      if (reqId === requestIdRef.current) {
        setMonthLoading(false);
      }
    }
  }, []);

  const loadData = useCallback(async () => {
    const reqId = ++requestIdRef.current;
    const { fromDate, toDate } = activeRangeRef.current;
    setError('');
    try {
      const [bookingsRes, venuesRes, deptsRes] = await Promise.all([
        api.getCalendarBookings({ fromDate, toDate }),
        api.getAdminVenues(),
        api.getDepartments()
      ]);

      if (reqId === requestIdRef.current && bookingsRes.success && bookingsRes.data) {
        setBookings(bookingsRes.data);
      }
      if (venuesRes.success && venuesRes.data) {
        setVenues(venuesRes.data);
      }
      if (deptsRes.success && deptsRes.data) {
        setDepartments(deptsRes.data);
      }
    } catch (err) {
      if (reqId === requestIdRef.current) {
        setError(err.message || 'Failed to load master campus calendar.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleReviewBooking = async (bookingId, status, rejectionReason) => {
    try {
      const res = await api.reviewBooking(bookingId, status, rejectionReason);
      if (res.success) {
        loadData();
      }
    } catch (err) {
      alert(err.message || 'Failed to review booking.');
    }
  };

  const handleAdminCancel = async (bookingId) => {
    try {
      const res = await api.adminCancelBooking(bookingId);
      if (res.success) {
        loadData();
      }
    } catch (err) {
      alert(err.message || 'Failed to cancel booking.');
    }
  };

  return (
    <div className="admin-calendar-page">
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
          <span className="role-tag admin" style={{ background: '#fee2e2', color: 'var(--color-ksit-maroon)', border: '1px solid #fca5a5', fontWeight: 700 }}>
            KSIT MASTER SCHEDULING
          </span>
          <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
        </div>
        <h1 className="page-title">Master Campus Facilities Calendar</h1>
        <p className="page-subtitle">View and oversee all scheduled events across every KSIT auditorium, seminar hall, and laboratory. Click any booking to review, approve, or cancel.</p>
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1.5rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="empty-state">
          <p>Loading master schedule...</p>
        </div>
      ) : (
        <InteractiveCalendar 
          bookings={bookings}
          venues={venues}
          departments={departments}
          isAdmin={true}
          isLoading={monthLoading}
          onReviewBooking={handleReviewBooking}
          onCancelBooking={handleAdminCancel}
          onMonthChange={fetchMonthBookings}
        />
      )}
    </div>
  );
}
