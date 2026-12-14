import React, { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import FacilityCard from './FacilityCard';
import {
  Search, SlidersHorizontal, RotateCcw, Building2, AlertCircle, RefreshCw, X, ArrowUpDown
} from 'lucide-react';

const VENUE_TYPES = [
  { value: 'ALL', label: 'All Venues' },
  { value: 'AUDITORIUM', label: 'Auditoriums' },
  { value: 'SEMINAR_HALL', label: 'Seminar Halls' },
  { value: 'CONFERENCE_HALL', label: 'Conference Halls' },
  { value: 'LABORATORY', label: 'Laboratories' }
];

const SORT_OPTIONS = [
  { value: 'name_asc', label: 'Name (A–Z)' },
  { value: 'name_desc', label: 'Name (Z–A)' },
  { value: 'capacity_asc', label: 'Capacity: Low to High' },
  { value: 'capacity_desc', label: 'Capacity: High to Low' },
  { value: 'type_asc', label: 'Venue Type' }
];

function getVenueAmenitiesList(venue) {
  const raw = venue?.amenities || venue?.equipment || '';
  if (!raw) return [];
  return raw.split(',').map((a) => a.trim()).filter(Boolean);
}

export default function VenueCatalogSection({
  venues = [],
  loading = false,
  error = '',
  onRetry,
  onBook,
  onPreview,
  isAdmin = false
}) {
  const [filterType, setFilterType] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [minCapacity, setMinCapacity] = useState('');
  const [maxCapacity, setMaxCapacity] = useState('');
  const [selectedAmenities, setSelectedAmenities] = useState([]);
  const [sortBy, setSortBy] = useState('name_asc');
  const [showAdvanced, setShowAdvanced] = useState(false);

  const availableAmenities = useMemo(() => {
    const map = new Map();
    venues.forEach((v) => {
      getVenueAmenitiesList(v).forEach((item) => {
        const key = item.toLowerCase();
        if (!map.has(key)) {
          map.set(key, item);
        }
      });
    });
    return Array.from(map.values()).sort((a, b) => a.localeCompare(b));
  }, [venues]);

  const parsedMin = minCapacity !== '' ? Number(minCapacity) : null;
  const parsedMax = maxCapacity !== '' ? Number(maxCapacity) : null;
  const capacityRangeError = useMemo(() => {
    if (
      (parsedMin !== null && (Number.isNaN(parsedMin) || parsedMin < 1 || !Number.isInteger(parsedMin))) ||
      (parsedMax !== null && (Number.isNaN(parsedMax) || parsedMax < 1 || !Number.isInteger(parsedMax)))
    ) {
      return 'Capacity filters must be positive whole numbers.';
    }
    if (parsedMin !== null && parsedMax !== null && parsedMin > parsedMax) {
      return 'Minimum capacity cannot exceed maximum capacity.';
    }
    return '';
  }, [parsedMin, parsedMax]);

  const activeFilterCount =
    (filterType !== 'ALL' ? 1 : 0) +
    (searchQuery.trim() ? 1 : 0) +
    (minCapacity !== '' ? 1 : 0) +
    (maxCapacity !== '' ? 1 : 0) +
    selectedAmenities.length;

  const hasActiveFilters = activeFilterCount > 0 || sortBy !== 'name_asc';

  const handleResetFilters = () => {
    setFilterType('ALL');
    setSearchQuery('');
    setMinCapacity('');
    setMaxCapacity('');
    setSelectedAmenities([]);
    setSortBy('name_asc');
  };

  const toggleAmenity = (amenity) => {
    setSelectedAmenities((prev) =>
      prev.some((a) => a.toLowerCase() === amenity.toLowerCase())
        ? prev.filter((a) => a.toLowerCase() !== amenity.toLowerCase())
        : [...prev, amenity]
    );
  };

  const filteredAndSortedVenues = useMemo(() => {
    if (capacityRangeError) return [];

    const q = searchQuery.trim().toLowerCase();
    const filtered = venues.filter((v) => {
      if (filterType !== 'ALL' && v.type !== filterType) {
        return false;
      }

      if (q) {
        const haystack = [
          v.name,
          v.code,
          v.building,
          v.floor,
          v.roomNumber,
          v.location,
          v.locationSummary,
          v.description,
          v.amenities,
          v.equipment
        ]
          .filter(Boolean)
          .join(' ')
          .toLowerCase();
        if (!haystack.includes(q)) {
          return false;
        }
      }

      const cap = Number(v.capacity ?? 0);
      if (parsedMin !== null && !Number.isNaN(parsedMin) && cap < parsedMin) {
        return false;
      }
      if (parsedMax !== null && !Number.isNaN(parsedMax) && cap > parsedMax) {
        return false;
      }

      if (selectedAmenities.length > 0) {
        const venueAmenitiesLower = getVenueAmenitiesList(v).map((a) => a.toLowerCase());
        const matchesAll = selectedAmenities.every((reqAmenity) =>
          venueAmenitiesLower.includes(reqAmenity.toLowerCase())
        );
        if (!matchesAll) {
          return false;
        }
      }

      return true;
    });

    return [...filtered].sort((a, b) => {
      switch (sortBy) {
        case 'name_desc':
          return (b.name || '').localeCompare(a.name || '');
        case 'capacity_asc':
          return (a.capacity ?? 0) - (b.capacity ?? 0) || (a.name || '').localeCompare(b.name || '');
        case 'capacity_desc':
          return (b.capacity ?? 0) - (a.capacity ?? 0) || (a.name || '').localeCompare(b.name || '');
        case 'type_asc':
          return (a.type || '').localeCompare(b.type || '') || (a.name || '').localeCompare(b.name || '');
        case 'name_asc':
        default:
          return (a.name || '').localeCompare(b.name || '');
      }
    });
  }, [venues, filterType, searchQuery, parsedMin, parsedMax, selectedAmenities, sortBy, capacityRangeError]);

  return (
    <div className="venue-catalog-wrapper">
      {/* Type Pills + Search + Sort + Filter Toggle */}
      <div className="ksit-catalog-filter-bar venue-discovery-bar">
        <div className="filter-pill-group">
          {VENUE_TYPES.map((t) => (
            <button
              key={t.value}
              type="button"
              className={`filter-pill ${filterType === t.value ? 'active' : ''}`}
              onClick={() => setFilterType(t.value)}
            >
              {t.label}{t.value === 'ALL' ? ` (${venues.length})` : ''}
            </button>
          ))}
        </div>

        <div className="venue-discovery-controls">
          <div className="catalog-search-wrapper">
            <Search size={16} className="search-icon-inside" />
            <input
              type="text"
              className="ksit-search-input"
              placeholder="Search name, code, block, floor, room, or equipment..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              aria-label="Search campus venues"
            />
          </div>

          <div className="sort-select-wrap">
            <ArrowUpDown size={14} className="sort-icon-inside" />
            <select
              className="form-control venue-sort-select"
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value)}
              aria-label="Sort venues"
            >
              {SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <button
            type="button"
            className={`btn btn-sm ${showAdvanced ? 'btn-primary' : 'btn-secondary'} venue-filter-toggle-btn`}
            onClick={() => setShowAdvanced((s) => !s)}
            aria-expanded={showAdvanced}
          >
            <SlidersHorizontal size={14} />
            <span>Filters</span>
            {(minCapacity !== '' || maxCapacity !== '' || selectedAmenities.length > 0) && (
              <span className="filter-count-pill">
                {(minCapacity !== '' ? 1 : 0) + (maxCapacity !== '' ? 1 : 0) + selectedAmenities.length}
              </span>
            )}
          </button>
        </div>
      </div>

      {/* Expandable Advanced Filters (Capacity & Amenities) */}
      {showAdvanced && (
        <div className="venue-advanced-panel">
          <div className="venue-advanced-grid">
            <div className="venue-capacity-group">
              <div className="form-group">
                <label className="form-label" htmlFor="filter-min-capacity">Min Capacity (seats)</label>
                <input
                  id="filter-min-capacity"
                  type="number"
                  min="1"
                  className="form-control"
                  placeholder="e.g. 50"
                  value={minCapacity}
                  onChange={(e) => setMinCapacity(e.target.value)}
                />
              </div>
              <div className="form-group">
                <label className="form-label" htmlFor="filter-max-capacity">Max Capacity (seats)</label>
                <input
                  id="filter-max-capacity"
                  type="number"
                  min="1"
                  className="form-control"
                  placeholder="e.g. 500"
                  value={maxCapacity}
                  onChange={(e) => setMaxCapacity(e.target.value)}
                />
              </div>
            </div>

            {availableAmenities.length > 0 && (
              <div className="venue-amenities-filter-group">
                <div className="form-label">
                  Required Amenities (matches all selected)
                </div>
                <div className="venue-amenity-filter-chips">
                  {availableAmenities.map((amenity) => {
                    const active = selectedAmenities.some((a) => a.toLowerCase() === amenity.toLowerCase());
                    return (
                      <button
                        key={amenity}
                        type="button"
                        className={`venue-amenity-filter-chip ${active ? 'active' : ''}`}
                        onClick={() => toggleAmenity(amenity)}
                        aria-pressed={active}
                      >
                        {amenity}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>

          {capacityRangeError && (
            <div className="alert alert-error" style={{ marginTop: '0.75rem' }}>
              <AlertCircle size={16} />
              <span>{capacityRangeError}</span>
            </div>
          )}
        </div>
      )}

      {/* Results Count + Active Filter Chips + Reset */}
      {!loading && !error && venues.length > 0 && (
        <div className="venue-results-meta-bar">
          <span className="venue-results-count">
            Showing <strong>{filteredAndSortedVenues.length}</strong> of <strong>{venues.length}</strong>{' '}
            {venues.length === 1 ? 'facility' : 'facilities'}
          </span>

          {hasActiveFilters && (
            <div className="active-filter-chips">
              {filterType !== 'ALL' && (
                <button type="button" className="active-filter-chip" onClick={() => setFilterType('ALL')}>
                  Type: {VENUE_TYPES.find((t) => t.value === filterType)?.label} <X size={12} />
                </button>
              )}
              {searchQuery.trim() && (
                <button type="button" className="active-filter-chip" onClick={() => setSearchQuery('')}>
                  Search: &ldquo;{searchQuery.trim()}&rdquo; <X size={12} />
                </button>
              )}
              {minCapacity !== '' && (
                <button type="button" className="active-filter-chip" onClick={() => setMinCapacity('')}>
                  Min: {minCapacity} seats <X size={12} />
                </button>
              )}
              {maxCapacity !== '' && (
                <button type="button" className="active-filter-chip" onClick={() => setMaxCapacity('')}>
                  Max: {maxCapacity} seats <X size={12} />
                </button>
              )}
              {selectedAmenities.map((a) => (
                <button key={a} type="button" className="active-filter-chip" onClick={() => toggleAmenity(a)}>
                  {a} <X size={12} />
                </button>
              ))}
              <button type="button" className="btn btn-secondary btn-sm" onClick={handleResetFilters}>
                <RotateCcw size={13} /> Reset Filters
              </button>
            </div>
          )}
        </div>
      )}

      {/* States: Loading / Error / Empty / Filtered Results */}
      {loading ? (
        <div className="ksit-empty-state">
          <div className="loading-spinner-institution"></div>
          <p>Retrieving KSIT campus facilities directory...</p>
        </div>
      ) : error ? (
        <div className="ksit-empty-state venue-error-state" role="alert">
          <AlertCircle className="empty-state-icon" style={{ color: 'var(--color-ksit-maroon, #cc1f1f)' }} />
          <h3 className="empty-state-title">Unable to Load Campus Venues</h3>
          <p className="empty-state-desc">{error}</p>
          {onRetry && (
            <button type="button" className="ksit-btn ksit-btn-navy" onClick={onRetry} style={{ marginTop: '1rem' }}>
              <RefreshCw size={15} />
              <span>Retry</span>
            </button>
          )}
        </div>
      ) : venues.length === 0 ? (
        <div className="ksit-empty-state">
          <Building2 className="empty-state-icon" />
          <h3 className="empty-state-title">No Campus Venues Registered Yet</h3>
          <p className="empty-state-desc">
            The campus facility registry is clean and ready. Administrators can sign in and add auditoriums, seminar halls, and conference halls.
          </p>
          {isAdmin && (
            <Link to="/admin/venues" className="ksit-btn ksit-btn-navy" style={{ display: 'inline-flex', marginTop: '1rem' }}>
              Add First Campus Venue
            </Link>
          )}
        </div>
      ) : filteredAndSortedVenues.length === 0 ? (
        <div className="ksit-empty-state">
          <Building2 className="empty-state-icon" />
          <h3 className="empty-state-title">No Matching Venues Found</h3>
          <p className="empty-state-desc">
            {capacityRangeError || 'Try adjusting your search keywords, capacity bounds, or required amenities.'}
          </p>
          <button type="button" className="btn btn-secondary" onClick={handleResetFilters} style={{ marginTop: '0.85rem' }}>
            <RotateCcw size={14} /> Reset All Filters
          </button>
        </div>
      ) : (
        <div className="ksit-facilities-grid">
          {filteredAndSortedVenues.map((venue) => (
            <FacilityCard
              key={venue.id}
              facility={venue}
              onBook={onBook}
              onPreview={onPreview}
            />
          ))}
        </div>
      )}
    </div>
  );
}
