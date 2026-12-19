import React, { useState, useEffect, useRef, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { resolveMediaUrl } from '../services/api';
import VenuePanoramaViewer from './VenuePanoramaViewer';
import {
  Building2,
  MapPin,
  Users,
  DoorOpen,
  ChevronLeft,
  ChevronRight,
  ArrowRight,
  Sparkles,
  ImageOff,
  Monitor,
  Volume2,
  Wifi,
  Wind,
  Check,
  Compass
} from 'lucide-react';

const PHOTO_ROTATE_INTERVAL_MS = 5000;
const PANORAMA_ROTATE_DURATION_MS = 10000;
const INTERACTION_PAUSE_MS = 2000;

function FacilityIcon({ name }) {
  const lower = (name || '').toLowerCase();
  if (lower.includes('project') || lower.includes('screen') || lower.includes('display') || lower.includes('smart')) {
    return <Monitor size={12} />;
  }
  if (lower.includes('audio') || lower.includes('sound') || lower.includes('mic') || lower.includes('speaker')) {
    return <Volume2 size={12} />;
  }
  if (lower.includes('wi-fi') || lower.includes('wifi') || lower.includes('internet') || lower.includes('lan')) {
    return <Wifi size={12} />;
  }
  if (lower.includes('ac') || lower.includes('air') || lower.includes('cool') || lower.includes('vent')) {
    return <Wind size={12} />;
  }
  return <Check size={12} />;
}

export default function HeroVenueCarousel({ venues = [], loading = false }) {
  const [activeIndex, setActiveIndex] = useState(0);
  const [isHovering, setIsHovering] = useState(false);
  const [isFocusedWithin, setIsFocusedWithin] = useState(false);
  const [isDraggingPanorama, setIsDraggingPanorama] = useState(false);
  const [isManuallyPaused, setIsManuallyPaused] = useState(false);
  const [prefersReducedMotion, setPrefersReducedMotion] = useState(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return false;
    return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  });
  const [brokenMedia, setBrokenMedia] = useState({});

  const manualResumeTimerRef = useRef(null);
  const lastTouchTsRef = useRef(0);

  useEffect(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return undefined;
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    const onChange = (e) => setPrefersReducedMotion(e.matches);
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  useEffect(() => {
    return () => {
      if (manualResumeTimerRef.current) {
        clearTimeout(manualResumeTimerRef.current);
      }
    };
  }, []);

  const total = venues.length;
  const safeIndex = total > 0 ? activeIndex % total : 0;
  const currentVenue = total > 0 ? venues[safeIndex] : null;

  const rawHeroUrl = currentVenue?.heroMediaUrl || '';
  const resolvedMediaUrl = rawHeroUrl ? resolveMediaUrl(rawHeroUrl) : '';
  const mediaKey = currentVenue
    ? `${currentVenue.id}-${currentVenue.heroMediaId || 'none'}-${rawHeroUrl}`
    : 'none';
  const hasUsableMedia = Boolean(resolvedMediaUrl) && !brokenMedia[mediaKey];
  const isPanoramaSlide = currentVenue?.heroDisplayMode === 'PANORAMA' && hasUsableMedia;

  const pauseForUserInteraction = useCallback(() => {
    setIsManuallyPaused(true);
    if (manualResumeTimerRef.current) {
      clearTimeout(manualResumeTimerRef.current);
    }
    manualResumeTimerRef.current = setTimeout(() => {
      setIsManuallyPaused(false);
      setIsHovering(false);
      setIsFocusedWithin(false);
    }, INTERACTION_PAUSE_MS);
  }, []);

  const handlePanoramaInteractionStart = useCallback(() => {
    setIsDraggingPanorama(true);
    if (manualResumeTimerRef.current) {
      clearTimeout(manualResumeTimerRef.current);
    }
    setIsManuallyPaused(true);
  }, []);

  const handlePanoramaInteractionEnd = useCallback(() => {
    setIsDraggingPanorama(false);
    setIsHovering(false);
    setIsFocusedWithin(false);
    if (manualResumeTimerRef.current) {
      clearTimeout(manualResumeTimerRef.current);
    }
    manualResumeTimerRef.current = setTimeout(() => {
      setIsManuallyPaused(false);
      setIsHovering(false);
      setIsFocusedWithin(false);
    }, INTERACTION_PAUSE_MS);
  }, []);

  const handleAdvanceSlide = useCallback(() => {
    if (total <= 1) return;
    setActiveIndex((prev) => (prev + 1) % total);
  }, [total]);

  // Standard photographs (and graceful unavailable-media fallbacks) advance on a 5-second cadence.
  // 360° panorama slides advance ONLY when VenuePanoramaViewer signals onRevolutionComplete.
  useEffect(() => {
    if (
      total <= 1 ||
      isPanoramaSlide ||
      isHovering ||
      isFocusedWithin ||
      isManuallyPaused ||
      prefersReducedMotion
    ) {
      return undefined;
    }
    const timer = setInterval(() => {
      setActiveIndex((prev) => (prev + 1) % total);
    }, PHOTO_ROTATE_INTERVAL_MS);
    return () => clearInterval(timer);
  }, [total, isPanoramaSlide, isHovering, isFocusedWithin, isManuallyPaused, prefersReducedMotion, safeIndex]);

  const handlePrev = () => {
    if (total <= 1) return;
    pauseForUserInteraction();
    setActiveIndex((prev) => (prev - 1 + total) % total);
  };

  const handleNext = () => {
    if (total <= 1) return;
    pauseForUserInteraction();
    setActiveIndex((prev) => (prev + 1) % total);
  };

  const handleGoToSlide = (idx) => {
    if (total <= 1) return;
    pauseForUserInteraction();
    setActiveIndex(idx);
  };

  const handleKeyDown = (e) => {
    if (total <= 1) return;
    if (e.key === 'ArrowLeft') {
      e.preventDefault();
      handlePrev();
    } else if (e.key === 'ArrowRight') {
      e.preventDefault();
      handleNext();
    }
  };

  const markCurrentMediaBroken = useCallback(() => {
    if (!currentVenue) return;
    setBrokenMedia((prev) => ({
      ...prev,
      [mediaKey]: true
    }));
  }, [currentVenue, mediaKey]);

  if (loading) {
    return (
      <div className="hero-carousel hero-carousel-fallback" aria-label="Loading featured campus venues">
        <div className="hero-carousel-empty">
          <div className="hero-empty-icon">
            <Building2 size={32} />
          </div>
          <h3 className="hero-empty-title">Loading Featured Venues</h3>
          <p className="hero-empty-desc">Retrieving campus auditoriums, seminar halls, and labs...</p>
        </div>
      </div>
    );
  }

  if (total === 0) {
    return (
      <div className="hero-carousel hero-carousel-fallback" aria-label="Campus venue showcase">
        <div className="hero-carousel-empty">
          <div className="hero-empty-icon">
            <Sparkles size={30} />
          </div>
          <h3 className="hero-empty-title">Campus Venues Ready to Explore</h3>
          <p className="hero-empty-desc">
            Browse campus auditoriums, seminar halls, conference suites, and laboratories to view specifications and 360° previews.
          </p>
          <Link to="/venues" className="ksit-btn ksit-btn-hero-gold ksit-btn-sm">
            <span>Browse Full Catalogue</span>
            <ArrowRight size={15} />
          </Link>
        </div>
      </div>
    );
  }

  const rawFacilities = currentVenue?.equipment || currentVenue?.amenities || '';
  const facilitiesList = rawFacilities
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
  const visibleFacilities = facilitiesList.slice(0, 4);
  const extraFacilitiesCount = Math.max(0, facilitiesList.length - visibleFacilities.length);

  const locationText = [currentVenue?.building, currentVenue?.floor].filter(Boolean).join(', ');

  return (
    <div
      className={`hero-carousel ${isPanoramaSlide ? 'is-panorama-mode' : ''}`}
      role="region"
      aria-roledescription="carousel"
      aria-label="Featured campus venues"
      tabIndex={0}
      onTouchStartCapture={() => {
        lastTouchTsRef.current = Date.now();
        setIsHovering(false);
        setIsFocusedWithin(false);
      }}
      onMouseEnter={() => {
        if (Date.now() - lastTouchTsRef.current < 1000) return;
        setIsHovering(true);
      }}
      onMouseLeave={() => setIsHovering(false)}
      onFocus={(e) => {
        if (e.target?.matches?.(':focus-visible')) {
          setIsFocusedWithin(true);
        }
      }}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget)) {
          setIsFocusedWithin(false);
        }
      }}
      onKeyDown={handleKeyDown}
    >
      {/* Full-bleed standard photo, interactive 360° panorama, or graceful unavailable fallback */}
      <div className="hero-carousel-media">
        {isPanoramaSlide ? (
          <div className="hero-panorama-shell" data-testid="hero-panorama-stage">
            <VenuePanoramaViewer
              key={mediaKey}
              panoramaUrl={resolvedMediaUrl}
              caption={currentVenue.heroMediaCaption}
              venueName={currentVenue.name}
              autoRotate={!prefersReducedMotion}
              autoPaused={isDraggingPanorama || isFocusedWithin || isManuallyPaused || (isHovering && !isPanoramaSlide)}
              rotationDurationMs={PANORAMA_ROTATE_DURATION_MS}
              compactHero
              onInteraction={pauseForUserInteraction}
              onInteractionStart={handlePanoramaInteractionStart}
              onInteractionEnd={handlePanoramaInteractionEnd}
              onRevolutionComplete={total > 1 ? handleAdvanceSlide : undefined}
              onLoadError={markCurrentMediaBroken}
            />
          </div>
        ) : hasUsableMedia ? (
          <img
            key={mediaKey}
            src={resolvedMediaUrl}
            alt={currentVenue.name}
            className={`hero-carousel-img ${prefersReducedMotion ? 'reduced-motion' : ''}`}
            onError={markCurrentMediaBroken}
          />
        ) : (
          <div className="hero-carousel-placeholder" role="status">
            <ImageOff size={36} />
            <strong>Selected Hero Media Unavailable</strong>
            <span>Please choose an active photo or 360° panorama in Featured Venues</span>
          </div>
        )}
        <div className="hero-carousel-gradient" />
      </div>

      {/* Top Bar: Mode Pill + Slide Counter */}
      <div className="hero-carousel-top">
        {isPanoramaSlide && (
          <span className="hero-mode-pill" data-testid="hero-mode-badge">
            <Compass size={13} />
            <span>360° Auto Preview</span>
          </span>
        )}
        <span className="hero-slide-counter" aria-live="polite">
          {safeIndex + 1} / {total}
        </span>
      </div>

      {/* Arrow Navigation Controls (shown only when multiple venues exist) */}
      {total > 1 && (
        <>
          <button
            type="button"
            className="hero-carousel-arrow prev"
            onClick={handlePrev}
            aria-label="Previous featured venue"
          >
            <ChevronLeft size={19} />
          </button>
          <button
            type="button"
            className="hero-carousel-arrow next"
            onClick={handleNext}
            aria-label="Next featured venue"
          >
            <ChevronRight size={19} />
          </button>
        </>
      )}

      {/* Bottom Dark Gradient Overlay with Venue Details & Dots */}
      <div className="hero-carousel-overlay">
        <div className="hero-carousel-bottom-row">
          <div className="hero-venue-details">
            <div className="hero-venue-header-accent">
              <h2 className="hero-venue-name">{currentVenue.name}</h2>

              <div className="hero-venue-meta-row">
                {locationText && (
                  <span className="hero-venue-meta-item">
                    <MapPin size={14} />
                    <span>{locationText}</span>
                  </span>
                )}
                {currentVenue.roomNumber && (
                  <span className="hero-venue-meta-item">
                    <DoorOpen size={14} />
                    <span>Room {currentVenue.roomNumber}</span>
                  </span>
                )}
                {currentVenue.capacity != null && (
                  <span className="hero-venue-meta-item">
                    <Users size={14} />
                    <span>Capacity: {currentVenue.capacity}</span>
                  </span>
                )}
              </div>
            </div>

            {visibleFacilities.length > 0 && (
              <div className="hero-venue-facilities" aria-label="Available facilities">
                {visibleFacilities.map((facility, idx) => (
                  <span key={`${facility}-${idx}`} className="hero-facility-chip">
                    <FacilityIcon name={facility} />
                    <span>{facility}</span>
                  </span>
                ))}
                {extraFacilitiesCount > 0 && (
                  <span className="hero-facility-chip extra">+{extraFacilitiesCount} more</span>
                )}
              </div>
            )}
          </div>

          {/* Carousel Dot Indicators (only when multiple venues exist) */}
          {total > 1 && (
            <div className="hero-carousel-dots" role="tablist" aria-label="Select featured venue slide">
              {venues.map((v, idx) => (
                <button
                  key={v.id}
                  type="button"
                  role="tab"
                  aria-selected={idx === safeIndex}
                  aria-label={`Slide ${idx + 1}: ${v.name}`}
                  className={`hero-carousel-dot ${idx === safeIndex ? 'active' : ''}`}
                  onClick={() => handleGoToSlide(idx)}
                />
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
