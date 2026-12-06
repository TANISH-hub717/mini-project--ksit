import React, { useState, useEffect } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import FacilityCard from '../components/FacilityCard';
import { 
  Building2, 
  Calendar, 
  ShieldCheck, 
  Clock, 
  Search, 
  ArrowRight, 
  Layers, 
  Award,
  FileCheck
} from 'lucide-react';
import heroCampusImg from '../assets/ksit/Slide1.jpg';

export default function LandingPage() {
  const { isAuthenticated, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [venues, setVenues] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filterType, setFilterType] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  useEffect(() => {
    api.getVenues().then(res => {
      if (res.success && res.data) {
        setVenues(res.data);
      }
    }).catch(err => {
      console.warn('Could not load venues:', err.message);
    }).finally(() => {
      setLoading(false);
    });
  }, []);

  const filteredVenues = venues.filter(v => {
    const matchesType = filterType === 'ALL' || v.type === filterType;
    const q = searchQuery.toLowerCase();
    const matchesSearch = !q || 
      v.name.toLowerCase().includes(q) || 
      (v.location && v.location.toLowerCase().includes(q)) ||
      (v.amenities && v.amenities.toLowerCase().includes(q));
    return matchesType && matchesSearch;
  });

  const handleBookVenue = (venue) => {
    if (!isAuthenticated) {
      navigate('/login');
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
            <div className="ksit-hero-pill pill-gold">
              <span>Autonomous VTU • NAAC A+ • NBA</span>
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

      {/* 2. KSIT Academic Departments Supported Ribbon */}
      <section className="ksit-dept-ribbon">
        <div className="dept-ribbon-inner">
          <span className="dept-ribbon-tag">Participating Departments & Cells:</span>
          <div className="dept-tags-scroll">
            <span className="dept-tag">CSE</span>
            <span className="dept-tag">AI & ML</span>
            <span className="dept-tag">ECE</span>
            <span className="dept-tag">CSD</span>
            <span className="dept-tag">CCE</span>
            <span className="dept-tag">Mechanical</span>
            <span className="dept-tag">Science & Humanities</span>
            <span className="dept-tag">MCA</span>
            <span className="dept-tag">M.Tech</span>
            <span className="dept-tag">KS-RIF</span>
            <span className="dept-tag">Training & Placements</span>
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

      {/* 4. 4-Step Booking Workflow */}
      <section className="ksit-workflow-section">
        <div className="ksit-section-header">
          <span className="ksit-section-pretitle">RESERVATION PROTOCOL</span>
          <h2 className="ksit-section-title">How Venue Reservation Works</h2>
          <div className="ksit-title-underline"></div>
          <p className="ksit-section-subtitle">
            A standardized 4-stage governance procedure aligned with KSIT campus administrative policies
          </p>
        </div>

        <div className="ksit-workflow-steps">
          <div className="ksit-step-card">
            <div className="step-badge">STEP 01</div>
            <h3>Select Venue</h3>
            <p>Browse college auditoriums, seminar halls, and smart labs with verified seating capacity and AV gear.</p>
          </div>

          <div className="ksit-step-card">
            <div className="step-badge">STEP 02</div>
            <h3>Check Live Availability</h3>
            <p>Test your target date and time window with our real-time availability checker to guarantee zero conflicts.</p>
          </div>

          <div className="ksit-step-card">
            <div className="step-badge">STEP 03</div>
            <h3>Submit Requisition</h3>
            <p>Specify event title, purpose, hosting department/club, expected attendee volume, and technical requirements.</p>
          </div>

          <div className="ksit-step-card">
            <div className="step-badge">STEP 04</div>
            <h3>Institutional Approval</h3>
            <p>Administration reviews and approves your requisition. Confirmed events automatically update the campus schedule.</p>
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

        {/* Filter and Search Bar */}
        <div className="ksit-catalog-filter-bar">
          <div className="filter-pill-group">
            <button 
              className={`filter-pill ${filterType === 'ALL' ? 'active' : ''}`}
              onClick={() => setFilterType('ALL')}
            >
              All Venues ({venues.length})
            </button>
            <button 
              className={`filter-pill ${filterType === 'AUDITORIUM' ? 'active' : ''}`}
              onClick={() => setFilterType('AUDITORIUM')}
            >
              Auditoriums
            </button>
            <button 
              className={`filter-pill ${filterType === 'SEMINAR_HALL' ? 'active' : ''}`}
              onClick={() => setFilterType('SEMINAR_HALL')}
            >
              Seminar Halls
            </button>
            <button 
              className={`filter-pill ${filterType === 'CONFERENCE_HALL' ? 'active' : ''}`}
              onClick={() => setFilterType('CONFERENCE_HALL')}
            >
              Conference Halls
            </button>
            <button 
              className={`filter-pill ${filterType === 'LABORATORY' ? 'active' : ''}`}
              onClick={() => setFilterType('LABORATORY')}
            >
              Laboratories
            </button>
          </div>

          <div className="catalog-search-wrapper">
            <Search size={16} className="search-icon-inside" />
            <input 
              type="text"
              className="ksit-search-input"
              placeholder="Search by venue name, block, or equipment..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
          </div>
        </div>

        {/* Venues Grid */}
        {loading ? (
          <div className="ksit-empty-state">
            <div className="loading-spinner-institution"></div>
            <p>Retrieving KSIT campus facilities directory...</p>
          </div>
        ) : filteredVenues.length === 0 ? (
          <div className="ksit-empty-state">
            <Building2 className="empty-state-icon" />
            <h3 className="empty-state-title">
              {venues.length === 0 ? 'No Campus Venues Registered Yet' : 'No Matching Venues Found'}
            </h3>
            <p className="empty-state-desc">
              {venues.length === 0 
                ? 'The campus facility registry is clean and ready. Administrators can sign in and add auditoriums, seminar halls, and conference halls.'
                : 'Try adjusting your search terms or classification filter.'}
            </p>
            {isAdmin && venues.length === 0 && (
              <Link to="/admin/venues" className="ksit-btn ksit-btn-navy" style={{ display: 'inline-flex', marginTop: '1rem' }}>
                Add First Campus Venue
              </Link>
            )}
          </div>
        ) : (
          <div className="ksit-facilities-grid">
            {filteredVenues.map(venue => (
              <FacilityCard 
                key={venue.id}
                facility={venue}
                onBook={handleBookVenue}
              />
            ))}
          </div>
        )}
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
    </div>
  );
}
