import React, { useCallback, useEffect, useState } from 'react';
import { api, resolveMediaUrl } from '../services/api';
import ConfirmationDialog from './ConfirmationDialog';
import VenuePanoramaViewer from './VenuePanoramaViewer';
import FormFieldLabel from './FormFieldLabel';
import { useFormEnterNavigation } from '../utils/formNavigation';
import {
  X, Upload, Link as LinkIcon, Star, Trash2, ArrowUp, ArrowDown,
  Compass, Image as ImageIcon, AlertCircle, CheckCircle2, Save
} from 'lucide-react';

export default function VenueMediaManagerModal({
  isOpen,
  venue,
  onClose,
  onMediaChanged,
  postCreateBanner = false
}) {
  const [mediaItems, setMediaItems] = useState([]);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [uploadProgress, setUploadProgress] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Multi-file upload queue with client-side previews
  const [pendingFiles, setPendingFiles] = useState([]);
  const { formRef: urlFormRef, handleKeyDown: handleUrlKeyDown } = useFormEnterNavigation();
  const { formRef: panoFormRef, handleKeyDown: handlePanoKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (!isOpen) return;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !submitting && onClose) onClose();
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [isOpen, submitting, onClose]);
  const [uploadCaption, setUploadCaption] = useState('');

  // External URL add form
  const [urlInput, setUrlInput] = useState('');
  const [urlCaption, setUrlCaption] = useState('');
  const [urlMakePrimary, setUrlMakePrimary] = useState(false);

  // Panorama upload / URL form
  const [panoMode, setPanoMode] = useState('upload'); // 'upload' | 'url'
  const [panoFile, setPanoFile] = useState(null);
  const [panoPreviewUrl, setPanoPreviewUrl] = useState('');
  const [panoUrlInput, setPanoUrlInput] = useState('');
  const [panoCaption, setPanoCaption] = useState('');

  // Inline caption edits & delete confirmation
  const [captionEdits, setCaptionEdits] = useState({});
  const [deleteTarget, setDeleteTarget] = useState(null);

  const loadMedia = useCallback(async () => {
    if (!venue?.id) return;
    setLoading(true);
    setError('');
    try {
      const res = await api.getVenueMedia(venue.id);
      const list = res.data || [];
      setMediaItems(list);
      const caps = {};
      list.forEach((m) => { caps[m.id] = m.caption || ''; });
      setCaptionEdits(caps);
    } catch (err) {
      setError(err.message || 'Failed to load venue media.');
    } finally {
      setLoading(false);
    }
  }, [venue?.id]);

  useEffect(() => {
    if (isOpen && venue?.id) {
      setError('');
      setSuccess('');
      setPendingFiles([]);
      setUploadCaption('');
      setUrlInput('');
      setUrlCaption('');
      setUrlMakePrimary(false);
      setPanoFile(null);
      setPanoPreviewUrl('');
      setPanoUrlInput('');
      setPanoCaption('');
      loadMedia();
    }
  }, [isOpen, venue?.id, loadMedia]);

  useEffect(() => {
    return () => {
      pendingFiles.forEach((p) => URL.revokeObjectURL(p.previewUrl));
      if (panoPreviewUrl) URL.revokeObjectURL(panoPreviewUrl);
    };
  }, [pendingFiles, panoPreviewUrl]);

  if (!isOpen || !venue) return null;

  const images = mediaItems
    .filter((m) => m.mediaType === 'IMAGE')
    .sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0) || a.id - b.id);
  const panorama = mediaItems.find((m) => m.mediaType === 'PANORAMA') || null;

  const handleFilesSelected = (e) => {
    const selected = Array.from(e.target.files || []);
    if (selected.length === 0) return;
    const mapped = selected.map((file) => ({
      file,
      previewUrl: URL.createObjectURL(file)
    }));
    setPendingFiles((prev) => [...prev, ...mapped]);
    e.target.value = '';
  };

  const handleUploadSelectedFiles = async () => {
    if (pendingFiles.length === 0 || submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      for (let i = 0; i < pendingFiles.length; i++) {
        setUploadProgress(`Uploading ${i + 1} of ${pendingFiles.length}...`);
        const fd = new FormData();
        fd.append('file', pendingFiles[i].file);
        fd.append('mediaType', 'IMAGE');
        if (uploadCaption.trim()) fd.append('caption', uploadCaption.trim());
        await api.uploadVenueMedia(venue.id, fd);
      }
      pendingFiles.forEach((p) => URL.revokeObjectURL(p.previewUrl));
      setPendingFiles([]);
      setUploadCaption('');
      setSuccess('Venue photographs uploaded successfully.');
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Image upload failed.');
    } finally {
      setUploadProgress('');
      setSubmitting(false);
    }
  };

  const handleAddImageUrl = async (e) => {
    e.preventDefault();
    if (!urlInput.trim() || submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      await api.addVenueMediaUrl(venue.id, {
        mediaUrl: urlInput.trim(),
        mediaType: 'IMAGE',
        caption: urlCaption.trim() || null,
        isPrimary: urlMakePrimary
      });
      setUrlInput('');
      setUrlCaption('');
      setUrlMakePrimary(false);
      setSuccess('Image URL added to venue gallery.');
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Failed to add image URL.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleSaveCaption = async (item) => {
    if (submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      await api.updateVenueMedia(venue.id, item.id, {
        caption: captionEdits[item.id] ?? ''
      });
      setSuccess('Caption updated.');
      await loadMedia();
    } catch (err) {
      setError(err.message || 'Failed to update caption.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleSetPrimary = async (item) => {
    if (submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      await api.setPrimaryVenueMedia(venue.id, item.id);
      setSuccess('Primary cover image updated.');
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Failed to set primary image.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleMoveOrder = async (index, direction) => {
    const swapIdx = index + direction;
    if (swapIdx < 0 || swapIdx >= images.length || submitting) return;
    const current = images[index];
    const neighbor = images[swapIdx];
    setError('');
    setSubmitting(true);
    try {
      await Promise.all([
        api.updateVenueMedia(venue.id, current.id, { displayOrder: swapIdx }),
        api.updateVenueMedia(venue.id, neighbor.id, { displayOrder: index })
      ]);
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Failed to reorder images.');
    } finally {
      setSubmitting(false);
    }
  };

  const probePanoramaUrl = (url) =>
    new Promise((resolve) => {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        resolve({
          ok: true,
          corsOk: true,
          width: img.naturalWidth,
          height: img.naturalHeight
        });
      };
      img.onerror = () => {
        const plain = new Image();
        plain.onload = () => {
          resolve({
            ok: true,
            corsOk: false,
            width: plain.naturalWidth,
            height: plain.naturalHeight
          });
        };
        plain.onerror = () => resolve({ ok: false, corsOk: false });
        plain.src = url;
      };
      img.src = url;
    });

  const probeFileDimensions = (file) =>
    new Promise((resolve) => {
      const objUrl = URL.createObjectURL(file);
      const img = new Image();
      img.onload = () => {
        const dims = { width: img.naturalWidth, height: img.naturalHeight };
        URL.revokeObjectURL(objUrl);
        resolve(dims);
      };
      img.onerror = () => {
        URL.revokeObjectURL(objUrl);
        resolve(null);
      };
      img.src = objUrl;
    });

  const validateEquirectangularRatio = (width, height) => {
    if (!width || !height) return null;
    const ratio = width / height;
    if (ratio < 1.8 || ratio > 2.2) {
      return `360° panoramas must use an equirectangular 2:1 aspect ratio (e.g., 4096×2048). Selected image is ${width}×${height}. Upload ordinary photos to the Venue Gallery instead.`;
    }
    return null;
  };

  const handleSavePanorama = async (e) => {
    e.preventDefault();
    if (submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      if (panoMode === 'upload') {
        if (!panoFile) {
          setError('Please select a 360° equirectangular image file.');
          setSubmitting(false);
          return;
        }
        const dims = await probeFileDimensions(panoFile);
        if (!dims) {
          setError('Unsupported or unreadable image file. Please select a valid JPEG, PNG, or WEBP panorama.');
          setSubmitting(false);
          return;
        }
        const ratioErr = validateEquirectangularRatio(dims.width, dims.height);
        if (ratioErr) {
          setError(ratioErr);
          setSubmitting(false);
          return;
        }
        setUploadProgress('Uploading 360° panorama...');
        const fd = new FormData();
        fd.append('file', panoFile);
        fd.append('mediaType', 'PANORAMA');
        if (panoCaption.trim()) fd.append('caption', panoCaption.trim());
        await api.uploadVenueMedia(venue.id, fd);
        if (panoPreviewUrl) URL.revokeObjectURL(panoPreviewUrl);
        setPanoFile(null);
        setPanoPreviewUrl('');
      } else {
        const candidate = panoUrlInput.trim();
        if (!candidate) {
          setError('Please enter a 360° panorama image URL.');
          setSubmitting(false);
          return;
        }
        setUploadProgress('Verifying 360° panorama URL...');
        const probe = await probePanoramaUrl(candidate);
        if (!probe.ok) {
          setError('Unable to load image from this URL. Verify the link is public, valid, and not expired.');
          setSubmitting(false);
          return;
        }
        if (!probe.corsOk) {
          setError('This external image host blocks cross-origin (CORS) WebGL access required for interactive 360° viewing. Please upload the panorama file directly instead.');
          setSubmitting(false);
          return;
        }
        const ratioErr = validateEquirectangularRatio(probe.width, probe.height);
        if (ratioErr) {
          setError(ratioErr);
          setSubmitting(false);
          return;
        }
        await api.addVenueMediaUrl(venue.id, {
          mediaUrl: candidate,
          mediaType: 'PANORAMA',
          caption: panoCaption.trim() || null
        });
        setPanoUrlInput('');
      }
      setPanoCaption('');
      setSuccess('360° panorama saved successfully.');
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Failed to save 360° panorama.');
    } finally {
      setUploadProgress('');
      setSubmitting(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget || submitting) return;
    setError('');
    setSuccess('');
    setSubmitting(true);
    try {
      await api.deleteVenueMedia(venue.id, deleteTarget.id);
      setDeleteTarget(null);
      setSuccess('Media item removed.');
      await loadMedia();
      if (onMediaChanged) onMediaChanged();
    } catch (err) {
      setError(err.message || 'Failed to delete media.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-dialog venue-media-modal" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '880px' }}>
        <div className="modal-header">
          <div>
            <h3 className="modal-title" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <ImageIcon size={20} style={{ color: 'var(--color-primary)' }} />
              Venue Media &amp; 360° Manager
            </h3>
            <div style={{ fontSize: '0.82rem', color: 'var(--color-text-muted)', marginTop: '0.15rem' }}>
              {venue.name} &bull; {images.length} {images.length === 1 ? 'photo' : 'photos'} &bull; {panorama ? '360° panorama active' : 'No 360° panorama'}
            </div>
          </div>
          <button type="button" className="btn-close" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ maxHeight: '78vh', overflowY: 'auto' }}>
          {postCreateBanner && (
            <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
              <CheckCircle2 size={17} />
              <span>
                <strong>Step 2 (Optional): Add Venue Photos &amp; 360° Panorama.</strong>{' '}
                Upload gallery images or a 2:1 equirectangular 360° panorama now, or click <em>Skip &amp; Finish</em> to configure media later.
              </span>
            </div>
          )}
          {error && (
            <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
              <AlertCircle size={17} />
              <span>{error}</span>
            </div>
          )}
          {success && (
            <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
              <CheckCircle2 size={17} />
              <span>{success}</span>
            </div>
          )}

          {/* Section 1: Upload / Add Gallery Photographs */}
          <div className="media-admin-section">
            <h4 className="media-admin-heading">1. Add Venue Photographs</h4>
            <div className="media-admin-two-col">
              {/* Direct File Upload */}
              <div className="media-admin-box">
                <label className="form-label">Upload Photos (JPEG, PNG, WEBP, GIF &bull; Max 10 MB)</label>
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp,image/gif"
                  multiple
                  onChange={handleFilesSelected}
                  className="form-control"
                  disabled={submitting}
                />
                <input
                  type="text"
                  className="form-control"
                  placeholder="Optional shared caption for selected files"
                  value={uploadCaption}
                  onChange={(e) => setUploadCaption(e.target.value)}
                  style={{ marginTop: '0.5rem' }}
                  disabled={submitting}
                />
                {pendingFiles.length > 0 && (
                  <div className="media-preview-strip">
                    {pendingFiles.map((item, idx) => (
                      <div key={idx} className="media-preview-chip">
                        <img src={item.previewUrl} alt={item.file.name} />
                        <button
                          type="button"
                          className="media-preview-remove"
                          onClick={() => {
                            URL.revokeObjectURL(item.previewUrl);
                            setPendingFiles((prev) => prev.filter((_, i) => i !== idx));
                          }}
                          aria-label="Remove preview"
                        >
                          &times;
                        </button>
                      </div>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  style={{ marginTop: '0.65rem' }}
                  disabled={pendingFiles.length === 0 || submitting}
                  onClick={handleUploadSelectedFiles}
                >
                  <Upload size={14} />
                  <span>{uploadProgress || `Upload ${pendingFiles.length || ''} Selected`}</span>
                </button>
              </div>

              {/* External Image URL */}
              <form ref={urlFormRef} onKeyDown={handleUrlKeyDown} className="media-admin-box" onSubmit={handleAddImageUrl}>
                <FormFieldLabel optional>Or Add External Image URL (https://)</FormFieldLabel>
                <input
                  type="url"
                  className="form-control"
                  placeholder="https://example.com/auditorium.jpg"
                  value={urlInput}
                  onChange={(e) => setUrlInput(e.target.value)}
                  disabled={submitting}
                />
                <input
                  type="text"
                  className="form-control"
                  placeholder="Caption (optional)"
                  value={urlCaption}
                  onChange={(e) => setUrlCaption(e.target.value)}
                  style={{ marginTop: '0.5rem' }}
                  disabled={submitting}
                />
                {urlInput.trim().startsWith('http') && (
                  <div className="media-url-preview-box">
                    <img src={urlInput.trim()} alt="URL preview" onError={(e) => { e.target.style.display = 'none'; }} />
                  </div>
                )}
                <label style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', fontSize: '0.82rem', marginTop: '0.5rem' }}>
                  <input
                    type="checkbox"
                    checked={urlMakePrimary}
                    onChange={(e) => setUrlMakePrimary(e.target.checked)}
                    disabled={submitting}
                  />
                  Set as primary cover image
                </label>
                <button
                  type="submit"
                  className="btn btn-secondary btn-sm"
                  style={{ marginTop: '0.65rem' }}
                  disabled={!urlInput.trim() || submitting}
                >
                  <LinkIcon size={14} /> Add Image URL
                </button>
              </form>
            </div>
          </div>

          {/* Section 2: Current Gallery */}
          <div className="media-admin-section">
            <h4 className="media-admin-heading">2. Gallery Photographs ({images.length})</h4>
            {loading ? (
              <p style={{ color: 'var(--color-text-muted)', fontSize: '0.9rem' }}>Loading media...</p>
            ) : images.length === 0 ? (
              <div className="empty-state" style={{ padding: '1.25rem' }}>
                <p style={{ margin: 0 }}>No photographs registered yet. Upload files or add an image URL above.</p>
              </div>
            ) : (
              <div className="media-admin-grid">
                {images.map((item, idx) => (
                  <div key={item.id} className={`media-admin-card ${item.isPrimary ? 'is-primary' : ''}`}>
                    <div className="media-admin-thumb-wrap">
                      <img src={resolveMediaUrl(item.mediaUrl)} alt={item.caption || venue.name} />
                      {item.isPrimary && (
                        <span className="media-primary-badge"><Star size={12} /> Primary</span>
                      )}
                      <span className="media-source-badge">{item.sourceType}</span>
                    </div>
                    <div className="media-admin-card-body">
                      <div style={{ display: 'flex', gap: '0.35rem' }}>
                        <input
                          type="text"
                          className="form-control"
                          style={{ fontSize: '0.8rem', padding: '0.3rem 0.5rem' }}
                          placeholder="Add caption..."
                          value={captionEdits[item.id] ?? ''}
                          onChange={(e) => setCaptionEdits((prev) => ({ ...prev, [item.id]: e.target.value }))}
                          disabled={submitting}
                        />
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => handleSaveCaption(item)}
                          disabled={submitting}
                          title="Save caption"
                        >
                          <Save size={13} />
                        </button>
                      </div>

                      <div className="media-admin-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={idx === 0 || submitting}
                          onClick={() => handleMoveOrder(idx, -1)}
                          title="Move earlier"
                        >
                          <ArrowUp size={13} />
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={idx === images.length - 1 || submitting}
                          onClick={() => handleMoveOrder(idx, 1)}
                          title="Move later"
                        >
                          <ArrowDown size={13} />
                        </button>
                        {!item.isPrimary && (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={submitting}
                            onClick={() => handleSetPrimary(item)}
                            title="Set as primary cover"
                          >
                            <Star size={13} /> Primary
                          </button>
                        )}
                        <button
                          type="button"
                          className="btn btn-outline-danger btn-sm"
                          disabled={submitting}
                          onClick={() => setDeleteTarget(item)}
                          title="Delete image"
                        >
                          <Trash2 size={13} />
                        </button>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Section 3: Optional 360° Panorama */}
          <div className="media-admin-section">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.75rem' }}>
              <h4 className="media-admin-heading" style={{ margin: 0 }}>
                <Compass size={16} style={{ verticalAlign: 'text-bottom', marginRight: '0.35rem' }} />
                3. Optional 360° Equirectangular Panorama (Max 1 per venue)
              </h4>
              {panorama && (
                <button
                  type="button"
                  className="btn btn-outline-danger btn-sm"
                  disabled={submitting}
                  onClick={() => setDeleteTarget(panorama)}
                >
                  <Trash2 size={13} /> Remove 360° View
                </button>
              )}
            </div>

            {panorama && (
              <div style={{ marginBottom: '0.9rem' }}>
                <VenuePanoramaViewer panoramaUrl={panorama.mediaUrl} caption={panorama.caption} venueName={venue.name} />
              </div>
            )}

            <form ref={panoFormRef} onKeyDown={handlePanoKeyDown} className="media-admin-box" onSubmit={handleSavePanorama}>
              <div style={{ display: 'flex', gap: '0.5rem', marginBottom: '0.6rem', flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className={`btn btn-sm ${panoMode === 'upload' ? 'btn-primary' : 'btn-secondary'}`}
                  onClick={() => setPanoMode('upload')}
                >
                  Upload 360° File
                </button>
                <button
                  type="button"
                  className={`btn btn-sm ${panoMode === 'url' ? 'btn-primary' : 'btn-secondary'}`}
                  onClick={() => setPanoMode('url')}
                >
                  360° Image URL
                </button>
              </div>

              {panoMode === 'upload' ? (
                <input
                  key="pano-file-input"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  className="form-control"
                  disabled={submitting}
                  onChange={(e) => {
                    const f = e.target.files?.[0] || null;
                    if (panoPreviewUrl) URL.revokeObjectURL(panoPreviewUrl);
                    setPanoFile(f);
                    setPanoPreviewUrl(f ? URL.createObjectURL(f) : '');
                  }}
                />
              ) : (
                <input
                  key="pano-url-input"
                  type="url"
                  className="form-control"
                  placeholder="https://example.com/hall-360.jpg"
                  value={panoUrlInput}
                  onChange={(e) => setPanoUrlInput(e.target.value)}
                  disabled={submitting}
                />
              )}

              <input
                type="text"
                className="form-control"
                placeholder="360° panorama caption (optional)"
                value={panoCaption}
                onChange={(e) => setPanoCaption(e.target.value)}
                style={{ marginTop: '0.5rem' }}
                disabled={submitting}
              />

              {panoMode === 'upload' && panoPreviewUrl && (
                <div className="media-url-preview-box" style={{ marginTop: '0.5rem' }}>
                  <img src={panoPreviewUrl} alt="360 preview" />
                </div>
              )}

              <button
                type="submit"
                className="btn btn-primary btn-sm"
                style={{ marginTop: '0.65rem' }}
                disabled={submitting || (panoMode === 'upload' ? !panoFile : !panoUrlInput.trim())}
              >
                <Compass size={14} /> {panorama ? 'Replace 360° Panorama' : 'Save 360° Panorama'}
              </button>
            </form>
          </div>
        </div>

        <div className="modal-footer">
          <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>
            {postCreateBanner ? 'Skip & Finish' : 'Done'}
          </button>
        </div>

        <ConfirmationDialog
          isOpen={Boolean(deleteTarget)}
          title="Delete Venue Media"
          message={`Are you sure you want to remove this ${deleteTarget?.mediaType === 'PANORAMA' ? '360° panorama' : 'photograph'}?`}
          confirmText="Delete"
          isDanger={true}
          loading={submitting}
          onConfirm={handleConfirmDelete}
          onCancel={() => setDeleteTarget(null)}
        />
      </div>
    </div>
  );
}
