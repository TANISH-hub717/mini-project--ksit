import React from 'react';
import {
  MapPin,
  Phone,
  Mail,
  ChevronRight
} from 'lucide-react';
import leftLogo from '../assets/ksit/leftlogo.png';
import sangamLogo from '../assets/ksit/sangam.jpeg';

export default function Footer() {
  return (
    <footer className="ksit-footer">
      {/* Top Banner / Accreditation Strip */}


      {/* Main Footer Widget Area */}
      <div className="ksit-footer-main">
        <div className="footer-container">
          <div className="ksit-footer-grid">
            {/* Col 1: Institute Overview */}
            <div className="footer-col footer-col-brand">
              <div className="footer-logo-wrap">
                <img src={sangamLogo} alt="Kammavari Sangham" className="footer-emblem" />
                <img src={leftLogo} alt="KSIT Crest" className="footer-emblem" />
              </div>
              <h3 className="footer-inst-title">K.S. INSTITUTE OF TECHNOLOGY</h3>
              <p className="footer-inst-sub">Kammavari Sangham (R) 1952, K.S. Group of Institutions (KSGI)</p>
              <p className="footer-desc">
                Established in 1999, KSIT is committed to pursuing global standards of excellence in technical education, research, and campus infrastructure governance.
              </p>
              {/* <div className="footer-contact-list">
                <div className="footer-contact-item">
                  <MapPin size={16} className="footer-icon" />
                  <span>No.14, Raghuvanahalli, Kanakapura Main Road, Bengaluru - 560109, Karnataka, India</span>
                </div>
                <div className="footer-contact-item">
                  <Phone size={16} className="footer-icon" />
                  <span>+91 9900710055 / 080-28435722 / 24</span>
                </div>
                <div className="footer-contact-item">
                  <Mail size={16} className="footer-icon" />
                  <span>principal@ksit.edu.in / facilities@ksit.edu.in</span>
                </div>
              </div> */}
            </div>

            {/* Col 2: Contact Information */}
            <div className="footer-col">
              <h4 className="footer-heading">
                <span className="footer-heading-bar"></span>
                Contact Us
              </h4>
              <div className="footer-contact-list" style={{ marginTop: 0 }}>
                <div className="footer-contact-item">
                  <MapPin size={16} className="footer-icon" />
                  <span>No.14, Raghuvanahalli, Kanakapura Main Road, Bengaluru - 560109, Karnataka, India</span>
                </div>
                <div className="footer-contact-item">
                  <Phone size={16} className="footer-icon" />
                  <span> 080-28427162 / 080-2842716</span>
                </div>
                <div className="footer-contact-item">
                  <Mail size={16} className="footer-icon" />
                  <span>principal@ksit.edu.in</span>
                </div>
              </div>
            </div>

            {/* Col 2: Important Links */}
            <div className="footer-col">
              <h4 className="footer-heading">
                <span className="footer-heading-bar"></span>
                Important Links
              </h4>
              <ul className="footer-links">

                <li>
                  <a href="https://vtu.ac.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> VTU Belagavi
                  </a>
                </li>
                <li>
                  <a href="https://www.ksit.ac.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Official KSIT Website
                  </a>
                </li>

              </ul>
            </div>



            {/* Col 5: Social & Institutional Badges */}
            <div className="footer-col">
              <h4 className="footer-heading">
                <span className="footer-heading-bar"></span>
                Connect With KSIT
              </h4>
              <p style={{ fontSize: '0.85rem', color: '#cbd5e1', marginBottom: '1rem', lineHeight: '1.4' }}>
                Follow official KSIT communications, campus announcements, and academic events.
              </p>
              <div className="footer-social-links">
                <a href="https://www.facebook.com/ksit.official/" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="Facebook" aria-label="Facebook">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M14 13.5h2.5l1-4H14v-2c0-1.03 0-2 2-2h1.5V2.14c-.326-.043-1.557-.14-2.857-.14C11.928 2 10 3.657 10 6.7v2.8H7v4h3V22h4v-8.5Z" />
                  </svg>
                </a>
                <a href="https://twitter.com/KSIT_official" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="Twitter" aria-label="Twitter">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M22.162 5.656a8.384 8.384 0 0 1-2.402.658A4.196 4.196 0 0 0 21.6 4c-.82.488-1.719.83-2.656 1.015a4.182 4.182 0 0 0-7.126 3.814 11.874 11.874 0 0 1-8.62-4.37 4.168 4.168 0 0 0-.566 2.103c0 1.45.738 2.731 1.86 3.481a4.168 4.168 0 0 1-1.894-.523v.052a4.185 4.185 0 0 0 3.355 4.101 4.21 4.21 0 0 1-1.89.072A4.185 4.185 0 0 0 7.97 16.65a8.394 8.394 0 0 1-6.191 1.732 11.83 11.83 0 0 0 6.41 1.88c7.693 0 11.9-6.373 11.9-11.9 0-.18-.005-.362-.013-.54a8.496 8.496 0 0 0 2.087-2.165Z" />
                  </svg>
                </a>
                <a href="https://www.instagram.com/ksit.official/" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="Instagram" aria-label="Instagram">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                    <rect x="2" y="2" width="20" height="20" rx="5" ry="5" />
                    <path d="M16 11.37A4 4 0 1 1 12.63 8 4 4 0 0 1 16 11.37z" />
                    <line x1="17.5" y1="6.5" x2="17.51" y2="6.5" />
                  </svg>
                </a>
                <a href="https://www.linkedin.com/company/k-s-institute-of-technology-bangalore" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="LinkedIn" aria-label="LinkedIn">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M6.94 5a2 2 0 1 1-4-.002 2 2 0 0 1 4 .002ZM7 8.48H3V21h4V8.48Zm6.32 0H9.34V21h3.94v-6.57c0-3.66 4.77-4 4.77 0V21H22v-7.93c0-6.17-7.06-5.94-8.72-2.91l.04-1.68Z" />
                  </svg>
                </a>
                <a href="https://youtu.be/_cNld3MaPtA" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="YouTube" aria-label="YouTube">
                  <svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path d="M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814ZM9.545 15.568V8.432L15.818 12l-6.273 3.568Z" />
                  </svg>
                </a>
              </div>

            </div>
          </div>
        </div>
      </div>

      {/* Bottom Legal & Copyright Bar */}
      <div className="ksit-footer-bottom">
        <div className="footer-container">
          <div className="footer-bottom-inner">

            <p className="footer-system-tag">
              Official Campus Resource Booking & Institutional Venue Management Portal
            </p>
          </div>
        </div>
      </div>
    </footer>
  );
}
