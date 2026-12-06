import React from 'react';
import { MapPin, Users, CalendarCheck } from 'lucide-react';
import aimlImg from '../assets/ksit/ksit_aiml.jpg';
import cseImg from '../assets/ksit/ksit_cse.jpg';
import eceImg from '../assets/ksit/ksit_ece.jpg';
import campusImg from '../assets/ksit/Slide1.jpg';

export default function FacilityCard({ facility, onBook }) {
  const amenitiesList = facility.amenities 
    ? facility.amenities.split(',').map(a => a.trim()).filter(Boolean)
    : [];

  const getTypeName = (type) => {
    switch (type) {
      case 'AUDITORIUM': return 'Auditorium';
      case 'SEMINAR_HALL': return 'Seminar Hall';
      case 'CONFERENCE_HALL': return 'Conference Hall';
      case 'LABORATORY': return 'Laboratory / Center';
      default: return type || 'Campus Venue';
    }
  };

  const getDefaultImage = (type) => {
    switch (type) {
      case 'AUDITORIUM':
        return campusImg;
      case 'SEMINAR_HALL':
        return aimlImg;
      case 'LABORATORY':
        return cseImg;
      case 'CONFERENCE_HALL':
      default:
        return eceImg;
    }
  };

  return (
    <div className="ksit-facility-card">
      <div className="facility-image-wrapper">
        <img 
          src={facility.imageUrl || getDefaultImage(facility.type)} 
          alt={facility.name} 
          className="facility-image"
          onError={(e) => { e.target.src = getDefaultImage(facility.type); }}
        />
        <div className="facility-badge-type">
          {getTypeName(facility.type)}
        </div>
        {facility.code && (
          <div className="facility-code-pill">
            {facility.code}
          </div>
        )}
      </div>

      <div className="facility-card-body">
        <div className="facility-header-row">
          <h3 className="facility-title">{facility.name}</h3>
        </div>
        
        <div className="facility-meta">
          <div className="meta-item">
            <MapPin size={14} className="meta-icon-pin" />
            <span>{facility.location || 'KSIT Campus Block'}</span>
          </div>
          <div className="meta-item">
            <Users size={14} className="meta-icon-users" />
            <span>Capacity: <strong>{facility.capacity}</strong> seats</span>
          </div>
        </div>

        {facility.description && (
          <p className="facility-description">{facility.description}</p>
        )}

        {amenitiesList.length > 0 && (
          <div className="amenities-chips">
            {amenitiesList.slice(0, 4).map((amenity, idx) => (
              <span key={idx} className="amenity-chip">
                {amenity}
              </span>
            ))}
            {amenitiesList.length > 4 && (
              <span className="amenity-chip">+{amenitiesList.length - 4} more</span>
            )}
          </div>
        )}

        <div className="facility-card-footer">
          <div className="facility-status-indicator">
            <span className="status-dot"></span>
            <span>Available for Requisition</span>
          </div>
          <button 
            className="ksit-btn ksit-btn-navy ksit-btn-sm"
            onClick={() => onBook(facility)}
          >
            <CalendarCheck size={14} />
            <span>Book Facility</span>
          </button>
        </div>
      </div>
    </div>
  );
}
