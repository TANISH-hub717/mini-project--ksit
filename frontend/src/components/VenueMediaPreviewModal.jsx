import React, { useEffect, useState } from 'react';
import { api } from '../services/api';
import VenueImageGallery from './VenueImageGallery';
import { X, MapPin, Users, CalendarCheck } from 'lucide-react';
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

export default function VenueMediaPreviewModal({ isOpen, venue, onClose, onBook }) {
  const [media, setMedia] = useState([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!isOpen || !venue?.id) return;
    let active = true;
    setLoading(true);
    api.getVenueMedia(venue.id)
      .then((res) => {
        if (active) setMedia(res.data || []);
      })
      .catch(() => {
        if (active) setMedia([]);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [isOpen, venue?.id]);

  if (!isOpen || !venue) return null;

  const images = media.filter((m) => m.mediaType === 'IMAGE');
  const panorama = media.find((m) => m.mediaType === 'PANORAMA') || null;
  const fallbackImg = getDefaultImage(venue.type);
  const amenitiesList = venue.amenities
    ? venue.amenities.split(',').map((a) => a.trim()).filter(Boolean)
    : [];

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-dialog venue-preview-modal" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '780px' }}>
        <div className="modal-header">
          <div>
            <h3 className="modal-title">{venue.name}</h3>
            <div style={{ display: 'flex', gap: '1rem', flexWrap: 'wrap', fontSize: '0.82rem', color: 'var(--color-text-muted)', marginTop: '0.2rem' }}>
              <span><MapPin size={13} style={{ verticalAlign: 'text-bottom' }} /> {venue.location || venue.locationSummary || 'KSIT Campus'}</span>
              <span><Users size={13} style={{ verticalAlign: 'text-bottom' }} /> Capacity: {venue.capacity} seats</span>
            </div>
          </div>
          <button type="button" className="btn-close" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ maxHeight: '76vh', overflowY: 'auto' }}>
          {loading ? (
            <div style={{ padding: '2rem', textAlign: 'center', color: 'var(--color-text-muted)' }}>
              Loading facility gallery...
            </div>
          ) : (
            <VenueImageGallery
              images={images}
              panorama={panorama}
              fallbackImage={fallbackImg}
              venueName={venue.name}
            />
          )}

          {venue.description && (
            <p style={{ marginTop: '1rem', fontSize: '0.9rem', color: 'var(--color-text-secondary)' }}>
              {venue.description}
            </p>
          )}

          {amenitiesList.length > 0 && (
            <div className="amenities-chips" style={{ marginTop: '0.75rem' }}>
              {amenitiesList.map((a, idx) => (
                <span key={idx} className="amenity-chip">{a}</span>
              ))}
            </div>
          )}
        </div>

        <div className="modal-footer">
          <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>
            Close
          </button>
          {onBook && (
            <button
              type="button"
              className="ksit-btn ksit-btn-navy ksit-btn-sm"
              onClick={() => {
                onClose();
                onBook(venue);
              }}
            >
              <CalendarCheck size={14} /> Book Facility
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
