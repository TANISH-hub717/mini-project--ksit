import React from 'react';
import { Link } from 'react-router-dom';
import { 
  MapPin, 
  Phone, 
  Mail, 
  ChevronRight 
} from 'lucide-react';
import leftLogo from '../assets/ksit/leftlogo.png';
import sangamLogo from '../assets/ksit/sangam.jpeg';
import rightLogo from '../assets/ksit/right-logo.png';

export default function Footer() {
  return (
    <footer className="ksit-footer">
      {/* Top Banner / Accreditation Strip */}
      <div className="ksit-footer-accreditation">
        <div className="footer-container">
          <div className="footer-accred-inner">
            <div className="footer-accred-item">
              <span className="accred-badge">Autonomous</span>
              <span>An Autonomous Institution under VTU, Approved by AICTE</span>
            </div>
            <div className="footer-accred-divider">|</div>
            <div className="footer-accred-item">
              <span className="accred-badge accred-naac">NAAC A+</span>
              <span>Accredited with A+ Grade | NBA Accredited (CSE & ECE)</span>
            </div>
            <div className="footer-accred-divider">|</div>
            <div className="footer-accred-item">
              <span className="accred-badge accred-cet">CET: E091</span>
              <span>COMED-K: E068</span>
            </div>
          </div>
        </div>
      </div>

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
              <div className="footer-contact-list">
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
                  <a href="https://www.aicte-india.org/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> AICTE Official Portal
                  </a>
                </li>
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
                <li>
                  <a href="https://kshec.ac.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> KSHEC Karnataka
                  </a>
                </li>
                <li>
                  <a href="https://easypay.axisbank.co.in/easyPay/makePayment?mid=MjYyODM%3D" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Online Fee Payment
                  </a>
                </li>
                <li>
                  <a href="https://ksit.ion-education.in/login" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Examination Portal
                  </a>
                </li>
              </ul>
            </div>

            {/* Col 3: Venue Governance & Cells */}
            <div className="footer-col">
              <h4 className="footer-heading">
                <span className="footer-heading-bar"></span>
                Campus Facilities
              </h4>
              <ul className="footer-links">
                <li>
                  <Link to="/venues">
                    <ChevronRight size={14} /> Facility Directory & Halls
                  </Link>
                </li>
                <li>
                  <Link to="/calendar">
                    <ChevronRight size={14} /> Campus Master Calendar
                  </Link>
                </li>
                <li>
                  <Link to="/book">
                    <ChevronRight size={14} /> Faculty Requisition Portal
                  </Link>
                </li>
                <li>
                  <a href="https://www.ksit.ac.in/grievance.html" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Grievance Redressal Cell
                  </a>
                </li>
                <li>
                  <a href="https://www.ksit.ac.in/privacy.html" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Venue Booking Policy
                  </a>
                </li>
                <li>
                  <a href="https://www.ksit.ac.in/contact.html" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Estate & Facilities Office
                  </a>
                </li>
              </ul>
            </div>

            {/* Col 4: Group of Institutions */}
            <div className="footer-col">
              <h4 className="footer-heading">
                <span className="footer-heading-bar"></span>
                KSGI Institutions
              </h4>
              <ul className="footer-links">
                <li>
                  <a href="https://ksgi.edu.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> KSGI Central Portal
                  </a>
                </li>
                <li>
                  <a href="https://www.kssem.edu.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> K.S. School of Engineering (KSSEM)
                  </a>
                </li>
                <li>
                  <a href="https://www.kssa.edu.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> K.S. School of Architecture (KSSA)
                  </a>
                </li>
                <li>
                  <a href="https://kspolytechnic.edu.in/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> K.S. Polytechnic
                  </a>
                </li>
                <li>
                  <a href="https://ksgi.edu.in/Best-PU-College-kspuc" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> K.S. Pre-University College
                  </a>
                </li>
                <li>
                  <a href="http://www.kammavaricreditsociety.com/" target="_blank" rel="noopener noreferrer">
                    <ChevronRight size={14} /> Kammavari Credit Co-op Society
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
                <a href="https://www.facebook.com/ksit.official/" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="Facebook">
                  <span style={{ fontWeight: '700', fontSize: '0.9rem' }}>fb</span>
                </a>
                <a href="https://www.instagram.com/ksit.official/" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="Instagram">
                  <span style={{ fontWeight: '700', fontSize: '0.9rem' }}>ig</span>
                </a>
                <a href="https://www.linkedin.com/company/k-s-institute-of-technology-bangalore" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="LinkedIn">
                  <span style={{ fontWeight: '700', fontSize: '0.9rem' }}>in</span>
                </a>
                <a href="https://youtu.be/_cNld3MaPtA" target="_blank" rel="noopener noreferrer" className="footer-social-icon" title="YouTube">
                  <span style={{ fontWeight: '700', fontSize: '0.9rem' }}>yt</span>
                </a>
              </div>
              <div style={{ marginTop: '1.25rem' }}>
                <img src={rightLogo} alt="KSIT Accreditations" style={{ maxWidth: '100%', height: 'auto', borderRadius: '4px', filter: 'brightness(1.05)' }} />
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Legal & Copyright Bar */}
      <div className="ksit-footer-bottom">
        <div className="footer-container">
          <div className="footer-bottom-inner">
            <p className="footer-copy">
              KSIT &nbsp;|&nbsp; Copyright &copy; 1999 - {new Date().getFullYear()} &nbsp;|&nbsp; K.S. Institute of Technology. All Rights Reserved.
            </p>
            <p className="footer-system-tag">
              Official Campus Resource Booking & Institutional Venue Management Portal
            </p>
          </div>
        </div>
      </div>
    </footer>
  );
}
