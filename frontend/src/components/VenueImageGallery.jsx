import React, { useEffect, useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight, Compass, Image as ImageIcon, Maximize2, X } from 'lucide-react';
import { resolveMediaUrl } from '../services/api';
import VenuePanoramaViewer from './VenuePanoramaViewer';

export default function VenueImageGallery({
  images = [],
  panorama = null,
  fallbackImage,
  venueName = 'Venue',
  compact = false
}) {
  const orderedImages = useMemo(() => {
    if (!Array.isArray(images) || images.length === 0) return [];
    const copy = [...images];
    copy.sort((a, b) => {
      if (Boolean(a.isPrimary) !== Boolean(b.isPrimary)) return a.isPrimary ? -1 : 1;
      return (a.displayOrder ?? 0) - (b.displayOrder ?? 0);
    });
    return copy;
  }, [images]);

  const [activeIndex, setActiveIndex] = useState(0);
  const [viewMode, setViewMode] = useState('photos'); // 'photos' | 'panorama'
  const [lightboxOpen, setLightboxOpen] = useState(false);
  const [failedUrls, setFailedUrls] = useState({});

  useEffect(() => {
    setActiveIndex(0);
    setViewMode('photos');
  }, [orderedImages.length, panorama?.id]);

  const activeItem = orderedImages[activeIndex] || null;
  const activeUrl = activeItem ? resolveMediaUrl(activeItem.mediaUrl) : '';
  const displaySrc = (!activeUrl || failedUrls[activeUrl]) ? fallbackImage : activeUrl;

  const handleNext = () => {
    if (orderedImages.length <= 1) return;
    setActiveIndex((prev) => (prev + 1) % orderedImages.length);
  };

  const handlePrev = () => {
    if (orderedImages.length <= 1) return;
    setActiveIndex((prev) => (prev - 1 + orderedImages.length) % orderedImages.length);
  };

  return (
    <div className={`venue-gallery ${compact ? 'venue-gallery-compact' : ''}`}>
      {panorama && (
        <div className="venue-gallery-mode-bar">
          <button
            type="button"
            className={`venue-gallery-mode-btn ${viewMode === 'photos' ? 'active' : ''}`}
            onClick={() => setViewMode('photos')}
          >
            <ImageIcon size={14} /> Photos ({orderedImages.length || 1})
          </button>
          <button
            type="button"
            className={`venue-gallery-mode-btn ${viewMode === 'panorama' ? 'active' : ''}`}
            onClick={() => setViewMode('panorama')}
          >
            <Compass size={14} /> 360° View
          </button>
        </div>
      )}

      {viewMode === 'panorama' && panorama ? (
        <VenuePanoramaViewer
          panoramaUrl={panorama.mediaUrl}
          caption={panorama.caption}
          venueName={venueName}
        />
      ) : (
        <>
          <div className="venue-gallery-stage">
            <img
              src={displaySrc}
              alt={activeItem?.caption || venueName}
              className="venue-gallery-main-img"
              onError={() => {
                if (activeUrl) {
                  setFailedUrls((prev) => ({ ...prev, [activeUrl]: true }));
                }
              }}
            />

            {orderedImages.length > 1 && (
              <>
                <button
                  type="button"
                  className="venue-gallery-nav prev"
                  onClick={handlePrev}
                  aria-label="Previous image"
                >
                  <ChevronLeft size={18} />
                </button>
                <button
                  type="button"
                  className="venue-gallery-nav next"
                  onClick={handleNext}
                  aria-label="Next image"
                >
                  <ChevronRight size={18} />
                </button>
              </>
            )}

            <button
              type="button"
              className="venue-gallery-fullscreen-btn"
              onClick={() => setLightboxOpen(true)}
              aria-label="Open fullscreen image"
              title="View fullscreen"
            >
              <Maximize2 size={15} />
            </button>

            {activeItem?.caption && (
              <div className="venue-gallery-caption">{activeItem.caption}</div>
            )}
          </div>

          {orderedImages.length > 1 && (
            <div className="venue-gallery-thumbs" role="list">
              {orderedImages.map((img, idx) => {
                const thumbUrl = resolveMediaUrl(img.mediaUrl);
                const thumbSrc = (!thumbUrl || failedUrls[thumbUrl]) ? fallbackImage : thumbUrl;
                return (
                  <button
                    key={img.id || idx}
                    type="button"
                    className={`venue-gallery-thumb ${idx === activeIndex ? 'active' : ''}`}
                    onClick={() => setActiveIndex(idx)}
                    aria-label={img.caption || `View image ${idx + 1}`}
                  >
                    <img
                      src={thumbSrc}
                      alt={img.caption || `${venueName} ${idx + 1}`}
                      onError={() => setFailedUrls((prev) => ({ ...prev, [thumbUrl]: true }))}
                    />
                  </button>
                );
              })}
            </div>
          )}
        </>
      )}

      {lightboxOpen && viewMode === 'photos' && (
        <div className="venue-lightbox-overlay" onClick={() => setLightboxOpen(false)}>
          <div className="venue-lightbox-content" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              className="venue-lightbox-close"
              onClick={() => setLightboxOpen(false)}
              aria-label="Close fullscreen view"
            >
              <X size={20} />
            </button>
            <img src={displaySrc} alt={activeItem?.caption || venueName} className="venue-lightbox-img" />
            {orderedImages.length > 1 && (
              <div className="venue-lightbox-nav-row">
                <button type="button" className="btn btn-secondary btn-sm" onClick={handlePrev}>
                  <ChevronLeft size={16} /> Prev
                </button>
                <span>{activeIndex + 1} / {orderedImages.length}</span>
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleNext}>
                  Next <ChevronRight size={16} />
                </button>
              </div>
            )}
            {activeItem?.caption && <div className="venue-lightbox-caption">{activeItem.caption}</div>}
          </div>
        </div>
      )}
    </div>
  );
}
