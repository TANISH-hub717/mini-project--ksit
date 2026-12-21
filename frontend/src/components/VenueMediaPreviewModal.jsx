import React, { useEffect, useState } from 'react';
import { api } from '../services/api';
import VenueImageGallery from './VenueImageGallery';
import {
  X, MapPin, Users, CalendarCheck, Building2, Layers, DoorOpen,
  FileText, CheckSquare
} from 'lucide-react';
import aimlImg from '../assets/ksit/ksit_aiml.jpg';
import cseImg from '../assets/ksit/ksit_cse.jpg';
import eceImg from '../assets/ksit/ksit_ece.jpg';
import campusImg from '../assets/ksit/Slide1.jpg';

function getDefaultImage(type) {
  switch (type) {
    case 'AUDITORIUM': return campusImg;
    case 'SEMINAR_HALL': return aimlImg;
    case 'LABORATORY': return cseImg;
    case 'CONFERENCE_HALL':
    default: return eceImg;
  }
}

function getTypeName(type) {
  switch (type) {
    case 'AUDITORIUM': return 'Auditorium';
    case 'SEMINAR_HALL': return 'Seminar Hall';
    case 'CONFERENCE_HALL': return 'Conference Hall';
    case 'LABORATORY': return 'Laboratory / Center';
    default: return type || 'Campus Venue';
  }
}

export default function VenueMediaPreviewModal({ isOpen, venue, onClose, onBook }) {
  const [media, setMedia] = useState([]);
  const [fullVenue, setFullVenue] = useState(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!isOpen || !venue?.id) return;
    let active = true;
    setLoading(true);
    setFullVenue(venue);

    Promise.all([
      api.getVenueMedia(venue.id).catch(() => ({ data: [] })),
      api.getVenueById(venue.id).catch(() => ({ data: null }))
    ])
      .then(([mediaRes, venueRes]) => {
        if (!active) return;
        setMedia(mediaRes?.data || []);
        if (venueRes?.data) {
          setFullVenue(venueRes.data);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => { active = false; };
  }, [isOpen, venue]);

  useEffect(() => {
    if (!isOpen) return;
    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [isOpen, onClose]);

  if (!isOpen || !venue) return null;

  const detail = fullVenue || venue;
  const images = media.filter((m) => m.mediaType === 'IMAGE');
  const panorama = media.find((m) => m.mediaType === 'PANORAMA') || null;
  const fallbackImg = getDefaultImage(detail.type);
  const rawAmenities = detail.amenities || detail.equipment || '';
  const amenitiesList = rawAmenities
    ? rawAmenities.split(',').map((a) => a.trim()).filter(Boolean)
    : [];

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-dialog venue-preview-modal venue-details-modal"
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-labelledby="venue-details-title"
        style={{ maxWidth: '820px' }}
      >
        <div className="modal-header venue-details-header">
          <div className="venue-details-title-block">
            <div className="venue-details-badges">
              <span className="venue-details-type-badge">{getTypeName(detail.type)}</span>
              {detail.code && <span className="venue-details-code-pill">{detail.code}</span>}
            </div>
            <h3 id="venue-details-title" className="modal-title" style={{ marginTop: '0.35rem' }}>
              {detail.name}
            </h3>
          </div>
          <button type="button" className="btn-close" onClick={onClose} aria-label="Close venue details">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body venue-details-body">
          {loading ? (
            <div className="venue-details-loading">
              <div className="loading-spinner-institution" aria-hidden="true"></div>
              <p>Loading facility gallery &amp; specifications...</p>
            </div>
          ) : (
            <VenueImageGallery
              images={images}
              panorama={panorama}
              fallbackImage={fallbackImg}
              venueName={detail.name}
            />
          )}

          {/* Structured Venue Specifications */}
          <div className="venue-details-specs-grid">
            {detail.building && (
              <div className="venue-spec-item">
                <Building2 size={15} className="venue-spec-icon" />
                <div>
                  <span className="venue-spec-label">Building / Block</span>
                  <span className="venue-spec-value">{detail.building}</span>
                </div>
              </div>
            )}

            {detail.floor && (
              <div className="venue-spec-item">
                <Layers size={15} className="venue-spec-icon" />
                <div>
                  <span className="venue-spec-label">Floor</span>
                  <span className="venue-spec-value">{detail.floor}</span>
                </div>
              </div>
            )}

            {detail.roomNumber && (
              <div className="venue-spec-item">
                <DoorOpen size={15} className="venue-spec-icon" />
                <div>
                  <span className="venue-spec-label">Room Number</span>
                  <span className="venue-spec-value">{detail.roomNumber}</span>
                </div>
              </div>
            )}

            {(detail.location || detail.locationSummary) && (
              <div className="venue-spec-item">
                <MapPin size={15} className="venue-spec-icon" />
                <div>
                  <span className="venue-spec-label">Location</span>
                  <span className="venue-spec-value">{detail.location || detail.locationSummary}</span>
                </div>
              </div>
            )}

            {detail.capacity && (
              <div className="venue-spec-item">
                <Users size={15} className="venue-spec-icon" />
                <div>
                  <span className="venue-spec-label">Maximum Capacity</span>
                  <span className="venue-spec-value">{detail.capacity} seats</span>
                </div>
              </div>
            )}
          </div>

          {detail.description && (
            <div className="venue-details-section">
              <h4 className="venue-details-section-title">Facility Overview</h4>
              <p className="venue-details-description">{detail.description}</p>
            </div>
          )}

          {amenitiesList.length > 0 && (
            <div className="venue-details-section">
              <h4 className="venue-details-section-title">
                <CheckSquare size={14} style={{ verticalAlign: 'text-bottom', marginRight: '0.35rem' }} />
                Available Equipment &amp; Amenities ({amenitiesList.length})
              </h4>
              <div className="amenities-chips">
                {amenitiesList.map((amenity, idx) => (
                  <span key={idx} className="amenity-chip">{amenity}</span>
                ))}
              </div>
            </div>
          )}

          {detail.bookingInstructions && (
            <div className="venue-details-instructions">
              <div className="venue-details-instructions-title">
                <FileText size={15} />
                <span>Booking Instructions</span>
              </div>
              <p>{detail.bookingInstructions}</p>
            </div>
          )}
        </div>

        <div className="modal-footer venue-details-footer">
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Close
          </button>
          {onBook && (
            <button
              type="button"
              className="ksit-btn ksit-btn-navy ksit-btn-md"
              onClick={() => {
                onClose();
                onBook(detail);
              }}
            >
              <CalendarCheck size={16} />
              <span>Book This Venue</span>
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
