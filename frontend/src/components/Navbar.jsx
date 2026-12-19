import React, { useState, useEffect } from 'react';
import { Link, NavLink, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import NotificationBell from './NotificationBell';
import {
  Building2,
  Calendar,
  PlusCircle,
  Clock,
  ShieldCheck,
  User as UserIcon,
  LogOut,
  Layers,
  Archive,
  Users,
  Phone,
  Bell,
  GitPullRequest,
  MapPin,
  Menu,
  X,
  ExternalLink
} from 'lucide-react';

import leftLogo from '../assets/ksit/leftlogo.png';
import sangamLogo from '../assets/ksit/sangam.jpeg';
import rightLogo from '../assets/ksit/right-logo.png';
import anniversaryLogo from '../assets/ksit/25_years_logo.jpg';

export default function Navbar() {
  const { user, isAuthenticated, isAdmin, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [pendingCount, setPendingCount] = useState(0);
  const [systemInitialized, setSystemInitialized] = useState(true);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const navigateToHomeSection = (sectionId = '') => {
    closeMobile();
    if (location.pathname !== '/') {
      navigate(sectionId ? `/#${sectionId}` : '/');
      return;
    }
    if (!sectionId) {
      if (location.hash) {
        navigate('/', { replace: true });
      }
      window.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }
    if (location.hash !== `#${sectionId}`) {
      navigate(`/#${sectionId}`, { replace: true });
    }
    const target = document.getElementById(sectionId);
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  };

  // Check system initialization status if not logged in
  useEffect(() => {
    if (!isAuthenticated) {
      api.getSystemStatus().then(res => {
        if (res.success && res.data) {
          setSystemInitialized(Boolean(res.data.hasAdmin ?? res.data.isInitialized));
        }
      }).catch(() => { });
    }
  }, [isAuthenticated]);

  // Load pending count for admin
  useEffect(() => {
    if (isAdmin) {
      api.getAdminStats().then(res => {
        if (res.success && res.data) {
          setPendingCount(res.data.pendingRequests ?? res.data.pendingApprovals ?? 0);
        }
      }).catch(() => { });
    }
  }, [isAdmin]);

  const handleLogout = () => {
    logout();
    setMobileMenuOpen(false);
    navigate('/login');
  };

  const closeMobile = () => {
    setMobileMenuOpen(false);
  };

  return (
    <header className="ksit-header-wrapper">
      {/* 1. Official Top Notification & Code Bar */}
      <div className="ksit-top-bar">
        <div className="ksit-header-container">
          <div className="ksit-top-inner">


            <div className="ksit-news-ticker">
              <div className="ticker-label">
                <Bell size={13} className="ticker-bell" />
                <span>Notice:</span>
              </div>
              <div className="ticker-content">
                <marquee behavior="" direction="">

                  <span className="ticker-text">
                    Campus facility reservations for technical seminars, and committee events require approval 48 hours prior to schedule.
                  </span>
                </marquee>
              </div>
            </div>

            <div className="ksit-top-links">


              <a
                href="https://www.ksit.ac.in/"
                target="_blank"
                rel="noopener noreferrer"
                className="top-portal-link"
                title="Official College Website"
              >
                <span>ksit.ac.in</span>
                <ExternalLink size={11} />
              </a>
            </div>
          </div>
        </div>
      </div>

      {/* 2. Official Institutional Masthead */}
      <div className="ksit-masthead">
        <div className="ksit-header-container">
          <div className="ksit-masthead-inner">
            {/* Logos on Left */}
            <div className="masthead-logos">
              <a href="https://www.ksit.ac.in/" target="_blank" rel="noopener noreferrer" title="Kammavari Sangham">
                <img src={sangamLogo} alt="Kammavari Sangham Logo" className="masthead-logo-sangam" />
              </a>
              <Link to="/" title="KSIT Home">
                <img src={leftLogo} alt="KSIT Crest" className="masthead-logo-ksit" />
              </Link>
            </div>

            {/* Central Typography */}
            <div className="masthead-center">
              <p className="inst-society">Kammavari Sangham (R) 1952, K.S. Group of Institutions</p>
              <h1 className="inst-college-name">
                <Link to="/" style={{ color: 'inherit', textDecoration: 'none' }}>
                  K. S. INSTITUTE OF TECHNOLOGY
                </Link>
              </h1>
              <p className="inst-autonomous">
                An Autonomous Institution under VTU, Approved by AICTE
              </p>
              <p className="inst-accreditation">
                <span className="accred-highlight">Accredited by NBA (CSE & ECE), NAAC with A+</span>
              </p>
              <p className="inst-address">
                <MapPin size={12} className="inline-pin" />
                No.14, Raghuvanahalli, Kanakapura Road, Bengaluru - 560109
              </p>
            </div>

            {/* Right Badges */}
            <div className="masthead-right">
              <img
                src={rightLogo}
                alt="AICTE VTU NBA NAAC Accredited"
                className="masthead-logo-accred"
              />
              <img
                src={anniversaryLogo}
                alt="25 Years of Excellence"
                className="masthead-logo-anniv"
              />
            </div>
          </div>
        </div>
      </div>

      {/* 3. Main Navigation Bar */}
      <nav className="ksit-navbar">
        <div className="ksit-header-container">
          <div className="ksit-nav-inner">
            {/* Mobile Menu Button */}
            <button
              className="ksit-mobile-toggle"
              onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
              aria-label="Toggle Navigation Menu"
            >
              {mobileMenuOpen ? <X size={22} /> : <Menu size={22} />}
            </button>

            {/* Portal Badge for Mobile */}
            <div className="mobile-brand-title">
              <Building2 size={16} />
              <span>KSIT Venue Booking</span>
            </div>

            {/* Desktop Navigation Links */}
            <div className={`ksit-nav-menu ${mobileMenuOpen ? 'mobile-open' : ''}`}>
              {!isAuthenticated ? (
                <>
                  <button
                    type="button"
                    onClick={() => navigateToHomeSection('')}
                    className={`ksit-nav-item ${location.pathname === '/' && !location.hash ? 'active' : ''}`}
                    style={{ background: 'none', border: 'none', cursor: 'pointer', fontFamily: 'inherit' }}
                  >
                    Home
                  </button>
                  <a
                    href="https://www.ksit.ac.in/about.html"
                    target="_blank"
                    rel="noopener noreferrer"
                    className="ksit-nav-item ksit-nav-external"
                    onClick={closeMobile}
                  >
                    <span>About KSIT</span>
                    <ExternalLink size={12} />
                  </a>
                  <NavLink
                    to="/venues"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    Browse Venues
                  </NavLink>

                </>
              ) : isAdmin ? (
                <>
                  <NavLink
                    to="/admin"
                    end
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <ShieldCheck size={14} />
                    <span>Overview</span>
                  </NavLink>
                  <NavLink
                    to="/admin/venues"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Building2 size={14} />
                    <span>Venue Catalog</span>
                  </NavLink>
                  <NavLink
                    to="/admin/requests"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Clock size={14} />
                    <span>Requisitions</span>
                    {pendingCount > 0 && <span className="nav-badge-count">{pendingCount}</span>}
                  </NavLink>
                  <NavLink
                    to="/admin/calendar"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Calendar size={14} />
                    <span>Master Calendar</span>
                  </NavLink>
                  <NavLink
                    to="/admin/departments"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Layers size={14} />
                    <span>Depts & Cells</span>
                  </NavLink>
                  <NavLink
                    to="/admin/history"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Archive size={14} />
                    <span>Audit Log</span>
                  </NavLink>
                  <NavLink
                    to="/admin/change-requests"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <GitPullRequest size={14} />
                    <span>Change Requests</span>
                  </NavLink>
                  <NavLink
                    to="/admin/faculty"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Users size={14} />
                    <span>Faculty</span>
                  </NavLink>
                </>
              ) : (
                <>
                  <NavLink
                    to="/dashboard"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    Faculty Dashboard
                  </NavLink>
                  <NavLink
                    to="/book"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <PlusCircle size={14} />
                    <span>Reserve Facility</span>
                  </NavLink>
                  <NavLink
                    to="/bookings"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Clock size={14} />
                    <span>My Requisitions</span>
                  </NavLink>
                  <NavLink
                    to="/calendar"
                    onClick={closeMobile}
                    className={({ isActive }) => `ksit-nav-item ${isActive ? 'active' : ''}`}
                  >
                    <Calendar size={14} />
                    <span>Campus Calendar</span>
                  </NavLink>
                </>
              )}
            </div>

            {/* Right Auth Area */}
            <div className="ksit-nav-auth">
              {!isAuthenticated ? (
                <div className="auth-button-group">
                  {!systemInitialized && (
                    <Link
                      to="/setup"
                      onClick={closeMobile}
                      className="ksit-btn ksit-btn-amber ksit-btn-sm"
                    >
                      Initialize Admin
                    </Link>
                  )}
                  <Link
                    to="/login"
                    onClick={closeMobile}
                    className="ksit-btn ksit-btn-outline-gold ksit-btn-sm"
                  >
                    Faculty Sign In
                  </Link>
                  <Link
                    to="/register"
                    onClick={closeMobile}
                    className="ksit-btn ksit-btn-gold ksit-btn-sm"
                  >
                    Register
                  </Link>
                </div>
              ) : (
                <div className="user-profile-widget">
                  <NotificationBell onNavigate={closeMobile} />
                  <Link
                    to="/profile"
                    onClick={closeMobile}
                    className="ksit-user-pill"
                    title={isAdmin ? 'Admin Profile & Security' : 'Faculty Profile & Preferences'}
                  >
                    <div className="user-avatar-badge">
                      {isAdmin ? <ShieldCheck size={14} /> : <UserIcon size={14} />}
                    </div>
                    <div className="user-pill-text">
                      <span className="user-name">{user?.fullName || (isAdmin ? 'Portal Admin' : 'Faculty')}</span>
                      <span className="user-role-badge">
                        {isAdmin ? 'ADMINISTRATOR' : (user?.designation || 'FACULTY')}
                      </span>
                    </div>
                  </Link>

                  <button
                    onClick={handleLogout}
                    className="ksit-logout-btn"
                    title="Sign Out of KSIT Portal"
                    aria-label="Logout"
                  >
                    <LogOut size={16} />
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </nav>
    </header>
  );
}
