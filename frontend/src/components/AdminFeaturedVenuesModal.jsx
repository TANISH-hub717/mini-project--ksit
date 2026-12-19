import React, { useState, useEffect, useMemo } from 'react';
import { api, resolveMediaUrl } from '../services/api';
import HeroVenueCarousel from './HeroVenueCarousel';
import {
  Sparkles,
  X,
  Search,
  Plus,
  ArrowUp,
  ArrowDown,
  Trash2,
  Eye,
  ListChecks,
  AlertCircle,
  CheckCircle2,
  Building2,
  Users,
  MapPin,
  Image as ImageIcon,
  Compass
} from 'lucide-react';

function sortVenueMedia(mediaList = []) {
  return [...mediaList].sort((a, b) => {
    if (Boolean(a.isPrimary) !== Boolean(b.isPrimary)) return a.isPrimary ? -1 : 1;
    if ((a.mediaType || '') !== (b.mediaType || '')) {
      return a.mediaType === 'IMAGE' ? -1 : 1;
    }
    return (a.displayOrder ?? 0) - (b.displayOrder ?? 0);
  });
}

export default function AdminFeaturedVenuesModal({ isOpen, venues = [], onClose, onSaved }) {
  const [selectedItems, setSelectedItems] = useState([]); // [{ venueId, mediaId, displayMode }]
  const [mediaByVenueId, setMediaByVenueId] = useState({});
  const [loadingMedia, setLoadingMedia] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [activeTab, setActiveTab] = useState('manage'); // 'manage' | 'preview'
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const activeVenues = useMemo(
    () => venues.filter((v) => Boolean(v.isActive ?? v.active ?? true)),
    [venues]
  );

  useEffect(() => {
    if (!isOpen) return;
    const preFeatured = activeVenues
      .filter((v) => Boolean(v.isFeatured ?? v.featured))
      .sort((a, b) => {
        const oa = a.featuredOrder ?? Number.MAX_SAFE_INTEGER;
        const ob = b.featuredOrder ?? Number.MAX_SAFE_INTEGER;
        if (oa !== ob) return oa - ob;
        return (a.name || '').localeCompare(b.name || '');
      })
      .map((v) => ({
        venueId: v.id,
        mediaId: v.heroMediaId ?? null,
        displayMode: v.heroDisplayMode ?? null
      }));
    setSelectedItems(preFeatured);
    setSearchQuery('');
    setTypeFilter('ALL');
    setActiveTab('manage');
    setError('');
  }, [isOpen, activeVenues]);

  useEffect(() => {
    if (!isOpen || activeVenues.length === 0) return;
    let cancelled = false;
    setLoadingMedia(true);

    Promise.allSettled(
      activeVenues.map(async (v) => {
        const res = await api.getVenueMedia(v.id);
        return { venueId: v.id, media: sortVenueMedia(res.data || []) };
      })
    ).then((results) => {
      if (cancelled) return;
      const nextMap = {};
      results.forEach((result) => {
        if (result.status === 'fulfilled') {
          nextMap[result.value.venueId] = result.value.media;
        }
      });
      setMediaByVenueId(nextMap);
      setLoadingMedia(false);
    });

    return () => {
      cancelled = true;
    };
  }, [isOpen, activeVenues]);

  useEffect(() => {
    if (!isOpen) return undefined;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !saving) onClose();
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [isOpen, saving, onClose]);

  const venuesById = useMemo(() => {
    const map = new Map();
    activeVenues.forEach((v) => map.set(v.id, v));
    return map;
  }, [activeVenues]);

  const selectedEntries = useMemo(() => {
    return selectedItems
      .map((item) => {
        const venue = venuesById.get(item.venueId);
        if (!venue) return null;
        const mediaList = mediaByVenueId[item.venueId] || [];
        const selectedMedia = mediaList.find((m) => m.id === item.mediaId) || null;
        return {
          venue,
          item,
          mediaList,
          selectedMedia
        };
      })
      .filter(Boolean);
  }, [selectedItems, venuesById, mediaByVenueId]);

  const previewSlides = useMemo(() => {
    return selectedEntries.map(({ venue, item, selectedMedia }) => ({
      ...venue,
      heroMediaId: selectedMedia?.id ?? null,
      heroDisplayMode: selectedMedia ? (item.displayMode || selectedMedia.mediaType) : null,
      heroMediaUrl: selectedMedia?.mediaUrl ?? null,
      heroMediaCaption: selectedMedia?.caption ?? null
    }));
  }, [selectedEntries]);

  const selectedIdSet = useMemo(
    () => new Set(selectedItems.map((i) => i.venueId)),
    [selectedItems]
  );

  const availableVenues = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return activeVenues.filter((v) => {
      if (typeFilter !== 'ALL' && v.type !== typeFilter) return false;
      if (!q) return true;
      const loc = `${v.building || ''} ${v.floor || ''} ${v.roomNumber || ''}`.toLowerCase();
      return (
        (v.name || '').toLowerCase().includes(q) ||
        loc.includes(q) ||
        (v.equipment || '').toLowerCase().includes(q)
      );
    });
  }, [activeVenues, searchQuery, typeFilter]);

  if (!isOpen) return null;

  const handleAdd = (venueId) => {
    if (selectedIdSet.has(venueId)) return;
    setError('');
    setSelectedItems((prev) => [...prev, { venueId, mediaId: null, displayMode: null }]);
  };

  const handleRemove = (venueId) => {
    setError('');
    setSelectedItems((prev) => prev.filter((item) => item.venueId !== venueId));
  };

  const handleSelectMedia = (venueId, mediaAsset) => {
    setError('');
    setSelectedItems((prev) =>
      prev.map((item) =>
        item.venueId === venueId
          ? {
              ...item,
              mediaId: mediaAsset.id,
              displayMode: mediaAsset.mediaType
            }
          : item
      )
    );
  };

  const handleMove = (index, direction) => {
    const target = index + direction;
    if (target < 0 || target >= selectedItems.length) return;
    setSelectedItems((prev) => {
      const next = [...prev];
      const temp = next[index];
      next[index] = next[target];
      next[target] = temp;
      return next;
    });
  };

  const handleSave = async () => {
    // Require explicit selection of an existing photograph or 360° panorama for every featured venue
    const missingSelection = selectedEntries.find(({ selectedMedia }) => !selectedMedia);
    if (missingSelection) {
      const mediaCount = missingSelection.mediaList.length;
      setError(
        mediaCount === 0
          ? `${missingSelection.venue.name} has no uploaded gallery photographs or 360° panoramas. Upload media in Venue Gallery or remove it from the hero list.`
          : `Please choose a photograph or 360° panorama for ${missingSelection.venue.name} before saving.`
      );
      setActiveTab('manage');
      return;
    }

    setSaving(true);
    setError('');
    try {
      const payload = {
        items: selectedEntries.map(({ item, selectedMedia }) => ({
          venueId: item.venueId,
          mediaId: selectedMedia.id,
          displayMode: selectedMedia.mediaType
        }))
      };
      const res = await api.updateFeaturedVenues(payload);
      if (res.success) {
        if (onSaved) await onSaved(res.data || []);
        onClose();
      }
    } catch (err) {
      setError(err.message || 'Failed to save featured hero media configuration.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={() => !saving && onClose()}>
      <div
        className="modal-dialog"
        onClick={(e) => e.stopPropagation()}
        style={{ maxWidth: '1040px', width: '96vw' }}
      >
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.55rem' }}>
            <Sparkles size={20} style={{ color: 'var(--color-ksit-gold)' }} />
            <div>
              <h3 className="modal-title" style={{ margin: 0 }}>
                Homepage Hero Media &amp; Featured Venues
              </h3>
              <p style={{ margin: '0.15rem 0 0', fontSize: '0.78rem', color: 'var(--color-text-muted)' }}>
                Choose unlimited featured venues, explicitly select either a standard photo or 360° panorama per venue, and preview live.
              </p>
            </div>
          </div>
          <button
            type="button"
            className="btn-close"
            onClick={() => !saving && onClose()}
            aria-label="Close featured venues manager"
          >
            <X size={18} />
          </button>
        </div>

        <div className="modal-body">
          {error && (
            <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
              <AlertCircle size={16} />
              <span>{error}</span>
            </div>
          )}

          {/* Switch between Media Configuration and Live Carousel Preview */}
          <div className="bookings-tabs-bar" style={{ marginBottom: '1rem' }}>
            <button
              type="button"
              className={`tab-btn ${activeTab === 'manage' ? 'active' : ''}`}
              onClick={() => setActiveTab('manage')}
            >
              <ListChecks size={15} />
              <span>Select Venues &amp; Hero Media ({selectedEntries.length})</span>
            </button>
            <button
              type="button"
              className={`tab-btn ${activeTab === 'preview' ? 'active' : ''}`}
              onClick={() => setActiveTab('preview')}
            >
              <Eye size={15} />
              <span>Preview Carousel Slides</span>
            </button>
          </div>

          {activeTab === 'preview' ? (
            <div style={{ maxWidth: '680px', margin: '0 auto' }}>
              <HeroVenueCarousel venues={previewSlides} loading={loadingMedia} />
              <p style={{ marginTop: '0.75rem', fontSize: '0.8rem', color: 'var(--color-text-muted)', textAlign: 'center' }}>
                Live hero preview ({previewSlides.length}{' '}
                {previewSlides.length === 1 ? 'venue' : 'venues'}): standard photos rotate every 5 seconds; 360° panoramas complete one full horizontal revolution before advancing.
              </p>
            </div>
          ) : (
            <div className="featured-manager-grid">
              {/* Left Column: Active Registered Venues Browser */}
              <div className="featured-manager-pane">
                <div className="featured-pane-header">
                  <strong>Active Registered Venues ({activeVenues.length})</strong>
                </div>

                <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.75rem' }}>
                  <div style={{ position: 'relative', flex: '1 1 180px' }}>
                    <Search
                      size={15}
                      style={{
                        position: 'absolute',
                        left: '0.65rem',
                        top: '50%',
                        transform: 'translateY(-50%)',
                        color: 'var(--color-text-muted)'
                      }}
                    />
                    <input
                      type="text"
                      className="form-control"
                      placeholder="Search active venues..."
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      style={{ paddingLeft: '2rem', fontSize: '0.84rem' }}
                    />
                  </div>
                  <select
                    className="form-control"
                    value={typeFilter}
                    onChange={(e) => setTypeFilter(e.target.value)}
                    style={{ width: 'auto', minWidth: '140px', fontSize: '0.84rem' }}
                  >
                    <option value="ALL">All Types</option>
                    <option value="AUDITORIUM">Auditorium</option>
                    <option value="SEMINAR_HALL">Seminar Hall</option>
                    <option value="CONFERENCE_HALL">Conference Hall</option>
                    <option value="LABORATORY">Laboratory</option>
                  </select>
                </div>

                <div className="featured-list-scroll" style={{ maxHeight: '440px' }}>
                  {availableVenues.length === 0 ? (
                    <div className="empty-state" style={{ padding: '1.5rem' }}>
                      <p style={{ margin: 0, fontSize: '0.85rem' }}>No active venues match your filter.</p>
                    </div>
                  ) : (
                    availableVenues.map((venue) => {
                      const isSelected = selectedIdSet.has(venue.id);
                      const vMedia = mediaByVenueId[venue.id] || [];
                      const imgCount = vMedia.filter((m) => m.mediaType === 'IMAGE').length;
                      const panoCount = vMedia.filter((m) => m.mediaType === 'PANORAMA').length;
                      const thumbSrc = venue.heroMediaUrl
                        ? resolveMediaUrl(venue.heroMediaUrl)
                        : vMedia[0]?.mediaUrl
                          ? resolveMediaUrl(vMedia[0].mediaUrl)
                          : '';
                      return (
                        <div key={venue.id} className={`featured-venue-row ${isSelected ? 'selected' : ''}`}>
                          <div className="featured-thumb">
                            {thumbSrc ? (
                              <img src={thumbSrc} alt={venue.name} />
                            ) : (
                              <Building2 size={18} style={{ color: 'var(--color-text-muted)' }} />
                            )}
                          </div>
                          <div className="featured-row-info">
                            <div className="featured-row-title">{venue.name}</div>
                            <div className="featured-row-meta">
                              <span>{venue.type?.replace(/_/g, ' ')}</span>
                              <span>• {venue.capacity} seats</span>
                              {!loadingMedia && (
                                <span>
                                  • {imgCount} {imgCount === 1 ? 'photo' : 'photos'}, {panoCount} 360°
                                </span>
                              )}
                            </div>
                          </div>
                          {isSelected ? (
                            <button
                              type="button"
                              className="btn btn-outline-danger btn-sm"
                              onClick={() => handleRemove(venue.id)}
                              title="Remove from hero carousel"
                            >
                              <CheckCircle2 size={13} />
                              <span>Added</span>
                            </button>
                          ) : (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => handleAdd(venue.id)}
                              title="Add to hero carousel"
                            >
                              <Plus size={13} />
                              <span>Add</span>
                            </button>
                          )}
                        </div>
                      );
                    })
                  )}
                </div>
              </div>

              {/* Right Column: Selected Hero Order & Exact Asset Picker */}
              <div className="featured-manager-pane">
                <div className="featured-pane-header">
                  <strong>Selected Hero Carousel &amp; Media ({selectedEntries.length})</strong>
                  {selectedEntries.length > 0 && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => setSelectedItems([])}
                      style={{ fontSize: '0.75rem', padding: '0.2rem 0.55rem' }}
                    >
                      Clear All
                    </button>
                  )}
                </div>

                <div className="featured-list-scroll" style={{ maxHeight: '440px' }}>
                  {selectedEntries.length === 0 ? (
                    <div className="empty-state" style={{ padding: '1.75rem 1rem' }}>
                      <Building2 size={28} style={{ color: 'var(--color-text-muted)', marginBottom: '0.4rem' }} />
                      <p style={{ margin: 0, fontSize: '0.84rem' }}>
                        No featured venues selected. Add venues from the left panel and choose whether each slide displays a standard photograph or a 360° panorama.
                      </p>
                    </div>
                  ) : (
                    selectedEntries.map(({ venue, item, mediaList, selectedMedia }, idx) => (
                      <div key={venue.id} className="featured-order-card">
                        <div className="featured-order-card-head">
                          <span className="featured-order-index">#{idx + 1}</span>
                          <div className="featured-row-info">
                            <div className="featured-row-title">{venue.name}</div>
                            <div className="featured-row-meta">
                              <span>
                                <MapPin size={11} style={{ verticalAlign: 'middle' }} /> {venue.building}
                                {venue.roomNumber ? `, Room ${venue.roomNumber}` : ''}
                              </span>
                              <span>
                                <Users size={11} style={{ verticalAlign: 'middle' }} /> {venue.capacity}
                              </span>
                            </div>
                          </div>
                          <div style={{ display: 'flex', gap: '0.25rem', alignItems: 'center' }}>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => handleMove(idx, -1)}
                              disabled={idx === 0}
                              aria-label={`Move ${venue.name} up`}
                              title="Move up"
                              style={{ padding: '0.28rem 0.4rem' }}
                            >
                              <ArrowUp size={13} />
                            </button>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => handleMove(idx, 1)}
                              disabled={idx === selectedEntries.length - 1}
                              aria-label={`Move ${venue.name} down`}
                              title="Move down"
                              style={{ padding: '0.28rem 0.4rem' }}
                            >
                              <ArrowDown size={13} />
                            </button>
                            <button
                              type="button"
                              className="btn btn-outline-danger btn-sm"
                              onClick={() => handleRemove(venue.id)}
                              aria-label={`Remove ${venue.name}`}
                              title="Remove"
                              style={{ padding: '0.28rem 0.4rem' }}
                            >
                              <Trash2 size={13} />
                            </button>
                          </div>
                        </div>

                        <div className="featured-media-selector">
                          <div className="featured-media-selector-label">
                            <span>Select Hero Display Asset (Photo or 360°):</span>
                            {selectedMedia ? (
                              <span style={{ color: selectedMedia.mediaType === 'PANORAMA' ? '#1e3a8a' : '#15803d' }}>
                                {selectedMedia.mediaType === 'PANORAMA'
                                  ? '360° Auto Panorama'
                                  : 'Standard Photo (5s)'}
                              </span>
                            ) : (
                              <span style={{ color: '#b45309' }}>Selection Required</span>
                            )}
                          </div>

                          {loadingMedia ? (
                            <span style={{ fontSize: '0.76rem', color: 'var(--color-text-muted)' }}>
                              Loading venue media gallery...
                            </span>
                          ) : mediaList.length === 0 ? (
                            <div className="featured-media-warning">
                              <AlertCircle size={14} style={{ flexShrink: 0, marginTop: '1px' }} />
                              <span>
                                No uploaded photographs or 360° panoramas found in this venue&apos;s gallery. Upload media in Venue Gallery first.
                              </span>
                            </div>
                          ) : (
                            <>
                              {!selectedMedia && (
                                <div className="featured-media-warning">
                                  <AlertCircle size={14} style={{ flexShrink: 0, marginTop: '1px' }} />
                                  <span>
                                    Choose an explicit photograph or 360° panorama below to display for this slide.
                                  </span>
                                </div>
                              )}
                              <div className="featured-media-options">
                                {mediaList.map((media, mIdx) => {
                                  const isPicked = item.mediaId === media.id;
                                  const isPano = media.mediaType === 'PANORAMA';
                                  const label =
                                    media.caption ||
                                    (isPano ? `360° Panorama ${mIdx + 1}` : `Photo ${mIdx + 1}`);
                                  return (
                                    <button
                                      key={media.id}
                                      type="button"
                                      className={`featured-media-option ${isPicked ? 'selected' : ''}`}
                                      onClick={() => handleSelectMedia(venue.id, media)}
                                      aria-pressed={isPicked}
                                      title={isPano ? 'Use as 360° Auto-Rotating Panorama' : 'Use as Standard Photograph'}
                                    >
                                      <div className="featured-media-thumb-box">
                                        <img src={resolveMediaUrl(media.mediaUrl)} alt={label} />
                                        <span className={`featured-media-type-chip ${isPano ? 'pano' : ''}`}>
                                          {isPano ? <Compass size={10} /> : <ImageIcon size={10} />}
                                          <span>{isPano ? '360°' : 'Photo'}</span>
                                        </span>
                                      </div>
                                      <span className="featured-media-caption">{label}</span>
                                    </button>
                                  );
                                })}
                              </div>
                            </>
                          )}
                        </div>
                      </div>
                    ))
                  )}
                </div>
              </div>
            </div>
          )}
        </div>

        <div className="modal-footer">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={onClose}
            disabled={saving}
          >
            Cancel
          </button>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            onClick={handleSave}
            disabled={saving}
          >
            <span>{saving ? 'Saving Carousel...' : `Save Hero Media (${selectedEntries.length})`}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
