import React, { useState, useEffect, useCallback, useRef } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import HeroVenueCarousel from '../components/HeroVenueCarousel';
import InteractiveCalendar, { getCalendarGridRange } from '../components/InteractiveCalendar';
import {
  Calendar,
  ShieldCheck,
  ArrowRight,
  Layers,
  FileCheck,
  Clock,
  AlertCircle
} from 'lucide-react';
import heroCampusImg from '../assets/ksit/ksit_building_hero.jpg';

export default function LandingPage() {
  const { user, isAuthenticated, isAdmin } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [venues, setVenues] = useState([]);
  const [featuredVenues, setFeaturedVenues] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [bookings, setBookings] = useState([]);
  const [featuredLoading, setFeaturedLoading] = useState(true);
  const [calendarLoading, setCalendarLoading] = useState(true);
  const [monthLoading, setMonthLoading] = useState(false);
  const [calendarError, setCalendarError] = useState('');

  const activeRangeRef = useRef(getCalendarGridRange(new Date()));
  const requestIdRef = useRef(0);

  const fetchMonthBookings = useCallback(async (fromDate, toDate) => {
    const reqId = ++requestIdRef.current;
    activeRangeRef.current = { fromDate, toDate };
    setMonthLoading(true);
    setCalendarError('');
    try {
      const bookingsRes = await api.getCalendarBookings({ fromDate, toDate });
      if (reqId === requestIdRef.current && bookingsRes.success && bookingsRes.data) {
        setBookings(bookingsRes.data);
      }
    } catch (err) {
      if (reqId === requestIdRef.current) {
        setCalendarError(err.message || 'Could not load campus schedule.');
      }
    } finally {
      if (reqId === requestIdRef.current) {
        setMonthLoading(false);
      }
    }
  }, []);

  const loadHomepageData = useCallback(async () => {
    const reqId = ++requestIdRef.current;
    const { fromDate, toDate } = activeRangeRef.current;
    setFeaturedLoading(true);
    setCalendarLoading(true);
    setCalendarError('');
    try {
      const [venuesRes, featuredRes, bookingsRes, deptsRes] = await Promise.all([
        api.getVenues(),
        api.getFeaturedVenues(),
        api.getCalendarBookings({ fromDate, toDate }),
        api.getDepartments()
      ]);
      if (venuesRes.success && venuesRes.data) {
        setVenues(venuesRes.data);
      } else {
        setVenues([]);
      }
      if (featuredRes.success && Array.isArray(featuredRes.data)) {
        setFeaturedVenues(featuredRes.data);
      } else {
        setFeaturedVenues([]);
      }
      if (reqId === requestIdRef.current && bookingsRes.success && bookingsRes.data) {
        setBookings(bookingsRes.data);
      }
      if (deptsRes.success && deptsRes.data) {
        setDepartments(deptsRes.data);
      }
    } catch (err) {
      setCalendarError(err.message || 'Could not load campus schedule.');
    } finally {
      setFeaturedLoading(false);
      setCalendarLoading(false);
    }
  }, []);

  useEffect(() => {
    loadHomepageData();
  }, [loadHomepageData]);

  useEffect(() => {
    const id = location.hash ? location.hash.replace('#', '') : '';
    if (!id) return;
    const timer = setTimeout(() => {
      const el = document.getElementById(id);
      if (el) {
        el.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }, 60);
    return () => clearTimeout(timer);
  }, [location.hash]);

  const handleSelectSlotToBook = (dateStr, selectedVenueId = '') => {
    const bookingState = {
      eventDate: dateStr,
      ...(selectedVenueId ? { preselectedVenueId: String(selectedVenueId) } : {})
    };
    if (!isAuthenticated) {
      navigate('/login', {
        state: {
          from: { pathname: '/book', state: bookingState }
        }
      });
    } else if (isAdmin) {
      navigate('/admin/requests');
    } else {
      navigate('/book', { state: bookingState });
    }
  };

  return (
    <div className="ksit-landing-page">
      {/* 1. Split-Screen KSIT Hero Section */}
      <section className="ksit-hero-split" aria-label="KSIT Campus Venue Portal Hero">
        {/* Left Panel: KSIT Building Backdrop + Gold Curved Divider */}
        <div className="ksit-hero-left">
          <div
            className="ksit-hero-left-bg"
            style={{ backgroundImage: `url(${heroCampusImg})` }}
            aria-hidden="true"
          />
          <div className="ksit-hero-left-overlay" aria-hidden="true" />

          <div className="ksit-hero-left-content">
            <div className="ksit-hero-accent-bar" aria-hidden="true" />

            <h1 className="ksit-hero-split-title">
              Discover. Explore.
              <br />
              <span className="ksit-hero-title-gold">Reserve.</span>
            </h1>

            <p className="ksit-hero-split-subtitle">
              Explore, check availability and reserve campus venues for academic and institutional events.
            </p>

            <div className="ksit-hero-split-actions">
              <Link to="/venues" className="ksit-btn ksit-btn-hero-gold ksit-btn-lg">
                <Calendar size={17} />
                <span>Explore Venues</span>
                <ArrowRight size={17} />
              </Link>

              <a href="#campus-schedule" className="ksit-btn ksit-btn-outline-white ksit-btn-lg">
                <Calendar size={17} />
                <span>View Campus Schedule</span>
              </a>
            </div>
          </div>

          {/* Angled Chevron Gold Split Divider */}
          <svg
            className="ksit-hero-divider-svg"
            viewBox="0 0 80 600"
            preserveAspectRatio="none"
            aria-hidden="true"
          >
            <path
              d="M 80 0 L 14 282 Q 8 300 14 318 L 80 600"
              fill="none"
              stroke="#facc15"
              strokeWidth="4.5"
              strokeLinejoin="round"
              vectorEffect="non-scaling-stroke"
            />
          </svg>
        </div>

        {/* Right Panel: Admin-Controlled Dynamic Featured Venue Carousel */}
        <div className="ksit-hero-right">
          <HeroVenueCarousel venues={featuredVenues} loading={featuredLoading} />
        </div>
      </section>

      {/* 2. Feature Highlights Grid */}
      <section className="ksit-features-section">
        <div className="ksit-section-header">
          <span className="ksit-section-pretitle">INSTITUTIONAL GOVERNANCE</span>
          <h2 className="ksit-section-title">Built for KSIT Academic Excellence</h2>
          <div className="ksit-title-underline"></div>
          <p className="ksit-section-subtitle">
            Ensuring high-stakes institutional events run smoothly with robust scheduling safeguards and administrative oversight.
          </p>
        </div>

        <div className="ksit-features-grid">
          <div className="ksit-feature-card">
            <div className="feature-icon-box">
              <ShieldCheck size={26} />
            </div>
            <h3>Conflict-Free Booking Engine</h3>
            <p>
              Automated timestamp and date overlap validation prevents simultaneous double-booking across all auditoriums and seminar halls.
            </p>
          </div>

          <div className="ksit-feature-card">
            <div className="feature-icon-box icon-gold">
              <Layers size={26} />
            </div>
            <h3>Department &amp; Society Catalog</h3>
            <p>
              Unified facility registry catering to academic branches, research foundations, student technical clubs, and cultural forums.
            </p>
          </div>

          <div className="ksit-feature-card">
            <div className="feature-icon-box icon-navy">
              <Clock size={26} />
            </div>
            <h3>Administrative Approval Workflow</h3>
            <p>
              Two-tier verification allows estate officers and college authorities to review AV equipment, attendee limits, and venue preparedness.
            </p>
          </div>
        </div>
      </section>

      {/* 3. Campus Master Schedule (Home Section) */}
      <section id="campus-schedule" className="ksit-catalog-section" style={{ paddingTop: '1rem' }}>
        <div className="ksit-section-header">
          <span className="ksit-section-pretitle">KSIT MASTER SCHEDULE</span>
          <h2 className="ksit-section-title">Campus Facilities Schedule</h2>
          <div className="ksit-title-underline"></div>
          <p className="ksit-section-subtitle">
            Inspect scheduled university events, seminar hall availability, and approved bookings across all KSIT campus venues
          </p>
        </div>

        {calendarError && (
          <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
            <AlertCircle size={18} />
            <span>{calendarError}</span>
          </div>
        )}

        {calendarLoading ? (
          <div className="empty-state">
            <p>Loading master campus schedule...</p>
          </div>
        ) : (
          <InteractiveCalendar
            bookings={bookings}
            venues={venues}
            departments={departments}
            isAdmin={isAdmin}
            currentUserId={user?.id || null}
            isLoading={monthLoading}
            onSelectSlotToBook={handleSelectSlotToBook}
            onManageBooking={(booking) => navigate(`/bookings?bookingId=${booking.id}`)}
            onMonthChange={fetchMonthBookings}
          />
        )}
      </section>

      {/* 4. Institutional Guidelines & Policy Section */}
      <section className="ksit-policy-section">
        <div className="ksit-policy-card">
          <div className="policy-card-header">
            <div className="policy-icon-badge">
              <FileCheck size={22} />
            </div>
            <div>
              <h3>KSIT Campus Venue Reservation &amp; Code of Conduct Guidelines</h3>
              <p>Estate &amp; Facilities Management Office • Academic Affairs Committee</p>
            </div>
          </div>
          <div className="policy-card-body">
            <ul className="policy-list">
              <li>
                <strong>Authorized Requisitions:</strong> Venue requests must be initiated by recognized KSIT faculty members, HODs, or designated faculty coordinators for student clubs.
              </li>
              <li>
                <strong>Advance Notice Requirement:</strong> Major auditoriums and seminar halls must be reserved at least <strong>48 hours</strong> prior to event commencement to facilitate AV and seating setup.
              </li>
              <li>
                <strong>Equipment &amp; Support:</strong> Specify AV requirements (wireless microphones, podium, high-definition projector, air-conditioning) during booking submission.
              </li>
              <li>
                <strong>Cleanliness &amp; Security:</strong> Organizers are responsible for maintaining venue decorum, timely conclusion of events, and ensuring all electrical equipment is powered down post-event.
              </li>
            </ul>
          </div>
        </div>
      </section>
    </div>
  );
}
