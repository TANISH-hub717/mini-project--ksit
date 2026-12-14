import React, { useState, useEffect, useCallback } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import VenueCatalogSection from '../components/VenueCatalogSection';
import VenueMediaPreviewModal from '../components/VenueMediaPreviewModal';
import { 
  Calendar, 
  ShieldCheck, 
  ArrowRight, 
  Layers, 
  Award,
  FileCheck,
  Clock
} from 'lucide-react';
import heroCampusImg from '../assets/ksit/Slide1.jpg';

export default function LandingPage() {
  const { isAuthenticated, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [venues, setVenues] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [previewVenue, setPreviewVenue] = useState(null);

  const loadVenues = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.getVenues();
      if (res.success && res.data) {
        setVenues(res.data);
      } else {
        setVenues([]);
      }
    } catch (err) {
      setError(err.message || 'Could not load campus venues. Please try again.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadVenues();
  }, [loadVenues]);

  const handleBookVenue = (venue) => {
    if (!isAuthenticated) {
      navigate('/login', {
        state: {
          from: { pathname: '/book', state: { preselectedVenueId: venue.id } }
        }
      });
    } else if (isAdmin) {
      navigate('/admin/venues');
    } else {
      navigate('/book', { state: { preselectedVenueId: venue.id } });
    }
  };

  return (
    <div className="ksit-landing-page">
      {/* 1. Official KSIT Hero Section */}
      <section className="ksit-hero-section">
        <div className="ksit-hero-backdrop" style={{ backgroundImage: `url(${heroCampusImg})` }}></div>
        <div className="ksit-hero-overlay"></div>
        
        <div className="ksit-hero-content">
          <div className="ksit-hero-badges-row">
            <div className="ksit-hero-pill">
              <Award size={15} className="hero-pill-icon" />
              <span>Kammavari Sangham (R) 1952 • K.S. Group of Institutions</span>
            </div>
          </div>

          <h1 className="ksit-hero-title">
            Campus Venue Reservation & Institutional Resource Portal
          </h1>

          <p className="ksit-hero-subtitle">
            The official scheduling and venue management platform for <strong>K. S. Institute of Technology</strong>. Facilitating seamless, conflict-free reservations of campus auditoriums, department seminar halls, smart conference suites, and research laboratories for academic symposiums, technical fests, guest lectures, and institutional assemblies.
          </p>

          <div className="ksit-hero-actions">
            <Link 
              to={isAuthenticated ? (isAdmin ? "/admin" : "/book") : "/login"} 
              className="ksit-btn ksit-btn-gold ksit-btn-lg"
            >
              <span>{isAuthenticated ? (isAdmin ? "Go to Admin Suite" : "Reserve a Facility") : "Sign In to Reserve"}</span>
              <ArrowRight size={18} />
            </Link>

            <Link 
              to="/calendar" 
              className="ksit-btn ksit-btn-outline-white ksit-btn-lg"
            >
              <Calendar size={18} />
              <span>Campus Master Schedule</span>
            </Link>

            <a 
              href="#facilities" 
              className="ksit-btn ksit-btn-ghost-white ksit-btn-lg"
            >
              <span>Browse Facilities</span>
            </a>
          </div>

          {/* Quick Stats Strip */}
          <div className="ksit-hero-stats">
            <div className="hero-stat-card">
              <span className="hero-stat-number">{venues.length > 0 ? venues.length : '12+'}</span>
              <span className="hero-stat-label">Campus Venues & Halls</span>
            </div>
            <div className="hero-stat-divider"></div>
            <div className="hero-stat-card">
              <span className="hero-stat-number">100%</span>
              <span className="hero-stat-label">Conflict-Free Schedule</span>
            </div>
            <div className="hero-stat-divider"></div>
            <div className="hero-stat-card">
              <span className="hero-stat-number">9</span>
              <span className="hero-stat-label">Academic Departments</span>
            </div>
            <div className="hero-stat-divider"></div>
            <div className="hero-stat-card">
              <span className="hero-stat-number">25 Yrs</span>
              <span className="hero-stat-label">Institutional Excellence</span>
            </div>
          </div>
        </div>
      </section>

      {/* 3. Feature Highlights Grid */}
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
            <h3>Department & Society Catalog</h3>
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

      {/* 5. Facility Catalog Section */}
      <section id="facilities" className="ksit-catalog-section">
        <div className="ksit-section-header">
          <span className="ksit-section-pretitle">CAMPUS INFRASTRUCTURE</span>
          <h2 className="ksit-section-title">Campus Venues & Seminar Halls</h2>
          <div className="ksit-title-underline"></div>
          <p className="ksit-section-subtitle">
            Auditoriums, conference facilities, and specialized department halls available for academic and institutional events
          </p>
        </div>

        <VenueCatalogSection
          venues={venues}
          loading={loading}
          error={error}
          onRetry={loadVenues}
          onBook={handleBookVenue}
          onPreview={setPreviewVenue}
          isAdmin={isAdmin}
        />
      </section>

      {/* 6. Institutional Guidelines & Policy Section */}
      <section className="ksit-policy-section">
        <div className="ksit-policy-card">
          <div className="policy-card-header">
            <div className="policy-icon-badge">
              <FileCheck size={22} />
            </div>
            <div>
              <h3>KSIT Campus Venue Reservation & Code of Conduct Guidelines</h3>
              <p>Estate & Facilities Management Office • Academic Affairs Committee</p>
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
                <strong>Equipment & Support:</strong> Specify AV requirements (wireless microphones, podium, high-definition projector, air-conditioning) during booking submission.
              </li>
              <li>
                <strong>Cleanliness & Security:</strong> Organizers are responsible for maintaining venue decorum, timely conclusion of events, and ensuring all electrical equipment is powered down post-event.
              </li>
            </ul>
          </div>
        </div>
      </section>
      <VenueMediaPreviewModal
        isOpen={Boolean(previewVenue)}
        venue={previewVenue}
        onClose={() => setPreviewVenue(null)}
        onBook={handleBookVenue}
      />
    </div>
  );
}
