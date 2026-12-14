import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import VenueCatalogSection from '../components/VenueCatalogSection';
import VenueMediaPreviewModal from '../components/VenueMediaPreviewModal';

export default function VenuesPage() {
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
      setError(err.message || 'Could not retrieve campus venues. Please try again.');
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
    <div className="venues-discovery-page">
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.35rem' }}>
          <span className="role-tag user" style={{ background: 'var(--color-primary-light)', color: 'var(--color-ksit-navy)', fontWeight: 700 }}>
            CAMPUS INFRASTRUCTURE
          </span>
          <span style={{ fontSize: '0.78rem', color: 'var(--color-text-muted)' }}>&bull; K.S. Institute of Technology</span>
        </div>
        <h1 className="page-title">Browse Campus Venues &amp; Seminar Halls</h1>
        <p className="page-subtitle">
          Search, filter by capacity or equipment, inspect 360° views and specifications, and reserve a facility.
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

      <VenueMediaPreviewModal
        isOpen={Boolean(previewVenue)}
        venue={previewVenue}
        onClose={() => setPreviewVenue(null)}
        onBook={handleBookVenue}
      />
    </div>
  );
}
