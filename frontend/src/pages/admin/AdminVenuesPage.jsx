import React, { useState, useEffect, useCallback } from 'react';
import { api } from '../../services/api';
import ConfirmationDialog from '../../components/ConfirmationDialog';
import VenueMediaManagerModal from '../../components/VenueMediaManagerModal';
import AdminFeaturedVenuesModal from '../../components/AdminFeaturedVenuesModal';
import FormFieldLabel from '../../components/FormFieldLabel';
import { useFormEnterNavigation } from '../../utils/formNavigation';
import {
  Building2,
  Plus,
  Edit,
  Power,
  Trash2,
  Users,
  MapPin,
  AlertCircle,
  X,
  Search,
  Image as ImageIcon,
  Sparkles
} from 'lucide-react';

export default function AdminVenuesPage() {
  const [venues, setVenues] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [searchQuery, setSearchQuery] = useState('');

  // Modal states
  const [showModal, setShowModal] = useState(false);
  const [editingVenue, setEditingVenue] = useState(null);
  const [venueToDelete, setVenueToDelete] = useState(null);
  const [mediaVenue, setMediaVenue] = useState(null);
  const [showFeaturedModal, setShowFeaturedModal] = useState(false);
  const { formRef, handleKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (!showModal) return;
    const onEsc = (e) => {
      if (e.key === 'Escape') setShowModal(false);
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [showModal]);
  const [mediaPostCreate, setMediaPostCreate] = useState(false);
  const [modalLoading, setModalLoading] = useState(false);

  // Form Fields
  const [name, setName] = useState('');
  const [type, setType] = useState('');
  const [capacity, setCapacity] = useState('');
  const [building, setBuilding] = useState('');
  const [floor, setFloor] = useState('');
  const [roomNumber, setRoomNumber] = useState('');
  const [amenities, setAmenities] = useState('');
  const [description, setDescription] = useState('');

  const loadVenues = useCallback(async () => {
    setError('');
    try {
      const res = await api.getAdminVenues();
      if (res.success && res.data) {
        setVenues(res.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to fetch venues.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadVenues();
  }, [loadVenues]);

  const openAddModal = () => {
    setEditingVenue(null);
    setName('');
    setType('');
    setCapacity('');
    setBuilding('');
    setFloor('');
    setRoomNumber('');
    setAmenities('');
    setDescription('');
    setShowModal(true);
  };

  const openEditModal = (venue) => {
    setEditingVenue(venue);
    setName(venue.name || '');
    setType(venue.type || '');
    setCapacity(venue.capacity || '');
    setBuilding(venue.building || (venue.location ? venue.location.split(',')[0].trim() : ''));
    setFloor(venue.floor || (venue.location && venue.location.split(',').length > 1 ? venue.location.split(',')[1].trim() : ''));
    setRoomNumber(venue.roomNumber || '');
    setAmenities(venue.amenities || venue.equipment || '');
    setDescription(venue.description || '');
    setShowModal(true);
  };

  const handleSaveVenue = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    if (!name.trim()) {
      setError('Venue name is required.');
      return;
    }

    if (!type) {
      setError('Please select a venue classification.');
      return;
    }

    if (!capacity || Number(capacity) < 1) {
      setError('Please enter a valid seating capacity.');
      return;
    }

    if (!building.trim() || !floor.trim()) {
      setError('Both Building/Block and Floor are required.');
      return;
    }

    setModalLoading(true);
    try {
      const locationSummary = `${building.trim()}, ${floor.trim()}${roomNumber.trim() ? ', ' + roomNumber.trim() : ''}`;

      const payload = {
        name: name.trim(),
        code: editingVenue?.code || null,
        type,
        capacity: Number(capacity),
        building: building.trim(),
        floor: floor.trim(),
        roomNumber: roomNumber.trim() || null,
        location: locationSummary,
        amenities: amenities.trim() || null,
        equipment: amenities.trim() || null,
        description: description.trim() || null,
        imageUrl: editingVenue?.imageUrl || null
      };

      if (editingVenue) {
        const res = await api.updateVenue(editingVenue.id, payload);
        if (res.success) {
          setSuccess(`Venue "${name}" updated successfully.`);
          setShowModal(false);
          loadVenues();
        }
      } else {
        const res = await api.createVenue(payload);
        if (res.success) {
          setSuccess(`Venue "${name}" registered successfully. You can optionally add gallery photos or a 360° panorama now.`);
          setShowModal(false);
          await loadVenues();
          if (res.data) {
            setMediaPostCreate(true);
            setMediaVenue(res.data);
          }
        }
      }
    } catch (err) {
      setError(err.message || 'Failed to save venue.');
    } finally {
      setModalLoading(false);
    }
  };

  const handleToggleActive = async (venue) => {
    setError('');
    setSuccess('');
    try {
      const res = await api.toggleActiveVenue(venue.id);
      if (res.success && res.data) {
        setVenues(prev => prev.map(v => v.id === venue.id ? res.data : v));
        setSuccess(`Venue "${venue.name}" is now ${(res.data.isActive ?? res.data.active) ? 'Active' : 'Inactive'}.`);
      }
    } catch (err) {
      setError(err.message || 'Failed to update venue status.');
    }
  };

  const handleConfirmDelete = async () => {
    if (!venueToDelete) return;
    setError('');
    setSuccess('');
    try {
      const res = await api.deleteVenue(venueToDelete.id);
      if (res.success) {
        setSuccess(`Venue "${venueToDelete.name}" has been decommissioned and removed successfully. Any pending requests were cancelled.`);
        setVenueToDelete(null);
        loadVenues();
      }
    } catch (err) {
      setError(err.message || 'Failed to decommission venue. Please check administrator permissions.');
      setVenueToDelete(null);
    }
  };

  const filteredVenues = venues.filter(v => {
    const q = searchQuery.toLowerCase();
    const loc = v.location || `${v.building || ''} ${v.floor || ''}`;
    return !q ||
      v.name.toLowerCase().includes(q) ||
      loc.toLowerCase().includes(q) ||
      (v.code && v.code.toLowerCase().includes(q));
  });

  return (
    <div className="admin-venues-page">
      <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '1rem' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
            <span className="role-tag admin" style={{ background: '#fee2e2', color: 'var(--color-ksit-maroon)', border: '1px solid #fca5a5', fontWeight: 700 }}>
              KSIT VENUE REGISTRY
            </span>
            <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
          </div>
          <h1 className="page-title">Facility Registry & Venues</h1>
          <p className="page-subtitle">Configure campus auditoriums, seminar halls, conference halls, and laboratories.</p>
        </div>

        <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => setShowFeaturedModal(true)}
            disabled={loading || venues.length === 0}
          >
            <Sparkles size={16} style={{ color: 'var(--color-ksit-gold)' }} />
            <span>
              Hero Featured ({venues.filter((v) => (v.isActive ?? v.active) && (v.isFeatured ?? v.featured)).length})
            </span>
          </button>

          <button className="btn btn-primary" onClick={openAddModal}>
            <Plus size={16} />
            <span>Add New Venue</span>
          </button>
        </div>
      </div>

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1.25rem' }}>
          <span>{success}</span>
        </div>
      )}

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {/* Search & Stats Bar */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.25rem', gap: '1rem', flexWrap: 'wrap' }}>
        <div style={{ fontSize: '0.9rem', color: 'var(--color-text-secondary)' }}>
          Showing <strong>{filteredVenues.length}</strong> of <strong>{venues.length}</strong> facilities
        </div>

        <div style={{ position: 'relative', width: '280px' }}>
          <Search size={16} style={{ position: 'absolute', left: '0.75rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--color-text-muted)' }} />
          <input
            type="text"
            className="form-control"
            placeholder="Search venue..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            style={{ paddingLeft: '2.25rem', width: '100%' }}
          />
        </div>
      </div>

      {/* Venues Table / Empty State */}
      {loading ? (
        <div className="empty-state">
          <p>Loading campus venue directory...</p>
        </div>
      ) : venues.length === 0 ? (
        <div className="empty-state">
          <Building2 className="empty-state-icon" />
          <h3 className="empty-state-title">No Venues Registered</h3>
          <p className="empty-state-desc">
            The facility database is currently empty. Add your campus auditoriums and seminar halls so faculty members can begin requesting reservations.
          </p>
          <button className="btn btn-primary" onClick={openAddModal}>
            <Plus size={16} />
            <span>Add First College Venue</span>
          </button>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="admin-table">
            <thead>
              <tr>
                <th>Venue Name & Code</th>
                <th>Classification</th>
                <th>Capacity</th>
                <th>Building & Floor</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredVenues.map(venue => (
                <tr key={venue.id} style={{ opacity: (venue.isActive ?? venue.active) ? 1 : 0.65 }}>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                      <Building2 size={16} style={{ color: 'var(--color-primary)' }} />
                      <strong style={{ color: 'var(--color-text-main)' }}>{venue.name}</strong>
                      {(venue.isActive ?? venue.active) && (venue.isFeatured ?? venue.featured) && (
                        <span
                          style={{
                            fontSize: '0.68rem',
                            fontWeight: 700,
                            padding: '0.12rem 0.42rem',
                            background: '#fef3c7',
                            color: '#92400e',
                            border: '1px solid #fde68a',
                            borderRadius: '999px'
                          }}
                        >
                          Hero #{(venue.featuredOrder ?? 0) + 1}
                          {venue.heroDisplayMode === 'PANORAMA'
                            ? ' • 360°'
                            : venue.heroDisplayMode === 'IMAGE'
                              ? ' • Photo'
                              : ''}
                        </span>
                      )}
                      {venue.code && (
                        <span style={{ fontSize: '0.7rem', padding: '0.1rem 0.35rem', background: 'var(--color-bg-subtle)', borderRadius: '3px' }}>
                          {venue.code}
                        </span>
                      )}
                    </div>
                    {venue.description && (
                      <div style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)', marginTop: '0.2rem', maxWidth: '300px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                        {venue.description}
                      </div>
                    )}
                  </td>
                  <td>
                    <span className="amenity-chip">
                      {venue.type.replace('_', ' ')}
                    </span>
                  </td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                      <Users size={14} style={{ color: 'var(--color-text-muted)' }} />
                      <span>{venue.capacity} seats</span>
                    </div>
                  </td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.3rem' }}>
                      <MapPin size={14} style={{ color: 'var(--color-text-muted)' }} />
                      <span>{venue.location || `${venue.building || ''}, ${venue.floor || ''}`}</span>
                    </div>
                  </td>
                  <td>
                    <span className={`status-badge ${(venue.isActive ?? venue.active) ? 'confirmed' : 'cancelled'}`}>
                      {(venue.isActive ?? venue.active) ? 'Active' : 'Deactivated'}
                    </span>
                  </td>
                  <td style={{ textAlign: 'right' }}>
                    <div style={{ display: 'flex', gap: '0.4rem', justifyContent: 'flex-end' }}>
                      <button
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setMediaPostCreate(false);
                          setMediaVenue(venue);
                        }}
                        title="Manage photos & 360° panorama"
                      >
                        <ImageIcon size={14} />
                      </button>

                      <button
                        className="btn btn-secondary btn-sm"
                        onClick={() => openEditModal(venue)}
                        title="Edit venue details"
                      >
                        <Edit size={14} />
                      </button>

                      <button
                        className={`btn btn-sm ${(venue.isActive ?? venue.active) ? 'btn-secondary' : 'btn-primary'}`}
                        onClick={() => handleToggleActive(venue)}
                        title={(venue.isActive ?? venue.active) ? "Deactivate venue" : "Activate venue"}
                      >
                        <Power size={14} />
                      </button>

                      <button
                        className="btn btn-outline-danger btn-sm"
                        onClick={() => setVenueToDelete(venue)}
                        title="Delete venue"
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Add / Edit Venue Modal */}
      {showModal && (
        <div className="modal-overlay" onClick={() => setShowModal(false)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '600px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <Building2 size={20} style={{ color: 'var(--color-primary)' }} />
                <h3 className="modal-title">
                  {editingVenue ? `Edit Venue: ${editingVenue.name}` : 'Register New Campus Venue'}
                </h3>
              </div>
              <button className="btn-close" onClick={() => setShowModal(false)}>
                <X size={18} />
              </button>
            </div>

            <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSaveVenue}>
              <div className="modal-body">
                <div className="form-group">
                  <FormFieldLabel required>Venue / Hall Name</FormFieldLabel>
                  <input
                    type="text"
                    className="form-control"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    required
                  />
                </div>

                <div className="form-grid-2">
                  <div className="form-group">
                    <FormFieldLabel required>Venue Classification</FormFieldLabel>
                    <select
                      className="form-control"
                      value={type}
                      onChange={(e) => setType(e.target.value)}
                      required
                    >
                      <option value="">Select Option...</option>
                      <option value="AUDITORIUM">Auditorium</option>
                      <option value="SEMINAR_HALL">Seminar Hall</option>
                      <option value="CONFERENCE_HALL">Conference Hall</option>
                      <option value="LABORATORY">Laboratory</option>
                    </select>
                  </div>

                  <div className="form-group">
                    <FormFieldLabel required>Seating Capacity</FormFieldLabel>
                    <input
                      type="number"
                      className="form-control"
                      min="1"
                      placeholder="Enter seating capacity"
                      value={capacity}
                      onChange={(e) => setCapacity(e.target.value)}
                      required
                    />
                  </div>
                </div>

                {/* Explicit Building, Floor, and Room Number */}
                <div className="form-grid-3 form-grid-3-venue">
                  <div className="form-group">
                    <FormFieldLabel required>Building / Block</FormFieldLabel>
                    <select
                      className="form-control"
                      value={building}
                      onChange={(e) => setBuilding(e.target.value)}
                      required
                    >
                      <option value="">Select Option...</option>
                      <option value="New Block">New Block</option>
                      <option value="Old Block">Old Block</option>
                      {building && building !== 'New Block' && building !== 'Old Block' && (
                        <option value={building}>{building}</option>
                      )}
                    </select>
                  </div>

                  <div className="form-group">
                    <FormFieldLabel required>Floor</FormFieldLabel>
                    <input
                      type="text"
                      className="form-control"
                      value={floor}
                      onChange={(e) => setFloor(e.target.value)}
                      required
                    />
                  </div>

                  <div className="form-group">
                    <FormFieldLabel optional>Room No.</FormFieldLabel>
                    <input
                      type="text"
                      className="form-control"
                      value={roomNumber}
                      onChange={(e) => setRoomNumber(e.target.value)}
                    />
                  </div>
                </div>

                <div className="form-group">
                  <FormFieldLabel optional>Standard Amenities / Equipment</FormFieldLabel>
                  <input
                    type="text"
                    className="form-control"
                    value={amenities}
                    onChange={(e) => setAmenities(e.target.value)}
                  />
                </div>

                <div className="form-group">
                  <FormFieldLabel optional>Description</FormFieldLabel>
                  <textarea
                    className="form-control"
                    rows="2"
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                  />
                </div>
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setShowModal(false)}
                  disabled={modalLoading}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary btn-sm"
                  disabled={modalLoading}
                >
                  <span>{modalLoading ? 'Saving...' : (editingVenue ? 'Update Venue' : 'Create Venue')}</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete Confirmation Dialog */}
      <ConfirmationDialog
        isOpen={!!venueToDelete}
        title="Decommission & Delete Venue"
        message={`Are you sure you want to delete "${venueToDelete?.name}"? Any pending reservation requests for this venue will be automatically cancelled with administrative notice, while historical booking records will be safely preserved for institutional audits.`}
        confirmText="Confirm Deletion"
        cancelText="Cancel"
        isDanger={true}
        onConfirm={handleConfirmDelete}
        onCancel={() => setVenueToDelete(null)}
      />

      <VenueMediaManagerModal
        isOpen={!!mediaVenue}
        venue={mediaVenue}
        postCreateBanner={mediaPostCreate}
        onClose={() => {
          setMediaVenue(null);
          setMediaPostCreate(false);
        }}
        onMediaChanged={loadVenues}
      />

      <AdminFeaturedVenuesModal
        isOpen={showFeaturedModal}
        venues={venues}
        onClose={() => setShowFeaturedModal(false)}
        onSaved={(savedFeatured) => {
          setSuccess(
            `Homepage hero carousel updated (${savedFeatured.length} featured ${savedFeatured.length === 1 ? 'venue' : 'venues'}).`
          );
          loadVenues();
        }}
      />
    </div>
  );
}
