package com.campus.booking.service;

import com.campus.booking.dto.VenueMediaResponse;
import com.campus.booking.dto.VenueMediaUpdateRequest;
import com.campus.booking.dto.VenueMediaUrlRequest;
import com.campus.booking.entity.Venue;
import com.campus.booking.entity.VenueMedia;
import com.campus.booking.entity.VenueMediaSourceType;
import com.campus.booking.entity.VenueMediaType;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.VenueMediaRepository;
import com.campus.booking.repository.VenueRepository;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class VenueMediaService {

    private static final Pattern SAFE_FILENAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+$");

    private final VenueRepository venueRepository;
    private final VenueMediaRepository venueMediaRepository;
    private final MediaStorageService mediaStorageService;

    public VenueMediaService(VenueRepository venueRepository,
                             VenueMediaRepository venueMediaRepository,
                             MediaStorageService mediaStorageService) {
        this.venueRepository = venueRepository;
        this.venueMediaRepository = venueMediaRepository;
        this.mediaStorageService = mediaStorageService;
    }

    @Transactional(readOnly = true)
    public List<VenueMediaResponse> getVenueMedia(Long venueId, boolean isAdmin) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        if (!isAdmin && !Boolean.TRUE.equals(venue.getIsActive())) {
            throw new ResourceNotFoundException("Venue not found with ID: " + venueId);
        }

        return venueMediaRepository.findByVenueIdOrderByMediaTypeAscDisplayOrderAscIdAsc(venueId)
                .stream()
                .map(VenueMediaResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    public VenueMediaResponse addMediaByUrl(Long venueId, VenueMediaUrlRequest req) {
        String cleanUrl = validateExternalImageUrl(req.getMediaUrl());
        VenueMediaType mediaType = req.getMediaType() != null ? req.getMediaType() : VenueMediaType.IMAGE;

        Venue venue = venueRepository.findByIdWithLock(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        if (mediaType == VenueMediaType.PANORAMA) {
            removeExistingPanorama(venueId);
        }

        VenueMedia media = new VenueMedia();
        media.setVenue(venue);
        media.setMediaType(mediaType);
        media.setSourceType(VenueMediaSourceType.URL);
        media.setMediaUrl(cleanUrl);
        media.setCaption(trimOrNull(req.getCaption()));

        if (mediaType == VenueMediaType.PANORAMA) {
            media.setDisplayOrder(0);
            media.setIsPrimary(false);
        } else {
            List<VenueMedia> existingImages = venueMediaRepository
                    .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE);
            int nextOrder = existingImages.stream()
                    .mapToInt(m -> m.getDisplayOrder() != null ? m.getDisplayOrder() : 0)
                    .max()
                    .orElse(-1) + 1;
            boolean makePrimary = Boolean.TRUE.equals(req.getIsPrimary()) || existingImages.isEmpty();
            if (makePrimary) {
                clearPrimaryImages(existingImages);
            }
            media.setDisplayOrder(nextOrder);
            media.setIsPrimary(makePrimary);
        }

        VenueMedia saved = venueMediaRepository.save(media);
        return VenueMediaResponse.fromEntity(saved);
    }

    @Transactional
    public VenueMediaResponse uploadMedia(Long venueId,
                                            MultipartFile file,
                                            VenueMediaType mediaType,
                                            String caption,
                                            Boolean isPrimary) {
        VenueMediaType targetType = mediaType != null ? mediaType : VenueMediaType.IMAGE;
        Venue venue = venueRepository.findByIdWithLock(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        StoredMediaResult stored = mediaStorageService.storeVenueImage(venueId, file);
        try {
            if (targetType == VenueMediaType.PANORAMA) {
                validatePanoramaDimensions(stored.width(), stored.height());
                removeExistingPanorama(venueId);
            }

            VenueMedia media = new VenueMedia();
            media.setVenue(venue);
            media.setMediaType(targetType);
            media.setSourceType(VenueMediaSourceType.UPLOAD);
            media.setMediaUrl(stored.mediaUrl());
            media.setStorageKey(stored.storageKey());
            media.setCaption(trimOrNull(caption));
            media.setMimeType(stored.mimeType());
            media.setWidth(stored.width());
            media.setHeight(stored.height());
            media.setFileSize(stored.fileSize());

            if (targetType == VenueMediaType.PANORAMA) {
                media.setDisplayOrder(0);
                media.setIsPrimary(false);
            } else {
                List<VenueMedia> existingImages = venueMediaRepository
                        .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE);
                int nextOrder = existingImages.stream()
                        .mapToInt(m -> m.getDisplayOrder() != null ? m.getDisplayOrder() : 0)
                        .max()
                        .orElse(-1) + 1;
                boolean makePrimary = Boolean.TRUE.equals(isPrimary) || existingImages.isEmpty();
                if (makePrimary) {
                    clearPrimaryImages(existingImages);
                }
                media.setDisplayOrder(nextOrder);
                media.setIsPrimary(makePrimary);
            }

            VenueMedia saved = venueMediaRepository.save(media);
            return VenueMediaResponse.fromEntity(saved);
        } catch (RuntimeException ex) {
            mediaStorageService.deleteByStorageKey(stored.storageKey());
            throw ex;
        }
    }

    @Transactional
    public VenueMediaResponse updateMedia(Long venueId, Long mediaId, VenueMediaUpdateRequest req) {
        venueRepository.findByIdWithLock(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        VenueMedia media = venueMediaRepository.findByIdAndVenueId(mediaId, venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found for this venue"));

        if (req.getCaption() != null) {
            media.setCaption(trimOrNull(req.getCaption()));
        }
        if (req.getDisplayOrder() != null && media.getMediaType() == VenueMediaType.IMAGE) {
            media.setDisplayOrder(req.getDisplayOrder());
        }
        if (Boolean.TRUE.equals(req.getIsPrimary())) {
            if (media.getMediaType() != VenueMediaType.IMAGE) {
                throw new BadRequestException("Only gallery photographs can be set as the primary cover image");
            }
            List<VenueMedia> existingImages = venueMediaRepository
                    .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE);
            clearPrimaryImages(existingImages);
            media.setIsPrimary(true);
        }

        VenueMedia saved = venueMediaRepository.save(media);
        return VenueMediaResponse.fromEntity(saved);
    }

    @Transactional
    public VenueMediaResponse setPrimaryMedia(Long venueId, Long mediaId) {
        venueRepository.findByIdWithLock(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        VenueMedia media = venueMediaRepository.findByIdAndVenueId(mediaId, venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found for this venue"));

        if (media.getMediaType() != VenueMediaType.IMAGE) {
            throw new BadRequestException("Only gallery photographs can be set as the primary cover image");
        }

        List<VenueMedia> existingImages = venueMediaRepository
                .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE);
        clearPrimaryImages(existingImages);
        media.setIsPrimary(true);

        VenueMedia saved = venueMediaRepository.save(media);
        return VenueMediaResponse.fromEntity(saved);
    }

    @Transactional
    public void deleteMedia(Long venueId, Long mediaId) {
        Venue venue = venueRepository.findByIdWithLock(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        VenueMedia media = venueMediaRepository.findByIdAndVenueId(mediaId, venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found for this venue"));

        if (venue.getHeroMediaId() != null && venue.getHeroMediaId().equals(mediaId)) {
            venue.setHeroMediaId(null);
            venue.setHeroDisplayMode(null);
            venueRepository.save(venue);
        }

        boolean wasPrimaryImage = media.getMediaType() == VenueMediaType.IMAGE && Boolean.TRUE.equals(media.getIsPrimary());
        String storageKey = media.getSourceType() == VenueMediaSourceType.UPLOAD ? media.getStorageKey() : null;

        venueMediaRepository.delete(media);
        venueMediaRepository.flush();

        if (wasPrimaryImage) {
            venueMediaRepository.findFirstByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE)
                    .ifPresent(next -> {
                        next.setIsPrimary(true);
                        venueMediaRepository.save(next);
                    });
        }

        if (storageKey != null) {
            mediaStorageService.deleteByStorageKey(storageKey);
        }
    }

    @Transactional(readOnly = true)
    public Resource loadVenueFileResource(Long venueId, String fileName, boolean isAdmin) {
        if (fileName == null || !SAFE_FILENAME_PATTERN.matcher(fileName).matches() || fileName.contains("..")) {
            throw new BadRequestException("Invalid media filename");
        }

        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        if (!isAdmin && !Boolean.TRUE.equals(venue.getIsActive())) {
            throw new ResourceNotFoundException("Venue not found with ID: " + venueId);
        }

        String storageKey = "venues/" + venueId + "/" + fileName;
        return mediaStorageService.loadAsResource(storageKey);
    }

    /**
     * Backward-compatibility helper for legacy single imageUrl field on VenueRequest.
     */
    @Transactional
    public void syncLegacyImageUrl(Venue venue, String rawImageUrl) {
        String trimmed = trimOrNull(rawImageUrl);
        if (trimmed == null) {
            return;
        }
        // Ignore internal API URLs that already point to uploaded media
        if (trimmed.startsWith("/api/venues/" + venue.getId() + "/media/files/")) {
            return;
        }
        String validatedUrl = validateExternalImageUrl(trimmed);

        List<VenueMedia> existingImages = venueMediaRepository
                .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venue.getId(), VenueMediaType.IMAGE);

        boolean alreadyPresent = existingImages.stream()
                .anyMatch(m -> validatedUrl.equals(m.getMediaUrl()));
        if (alreadyPresent) {
            return;
        }

        boolean hasPrimaryUpload = existingImages.stream()
                .anyMatch(m -> Boolean.TRUE.equals(m.getIsPrimary()) && m.getSourceType() == VenueMediaSourceType.UPLOAD);

        VenueMedia media = new VenueMedia();
        media.setVenue(venue);
        media.setMediaType(VenueMediaType.IMAGE);
        media.setSourceType(VenueMediaSourceType.URL);
        media.setMediaUrl(validatedUrl);
        int nextOrder = existingImages.stream()
                .mapToInt(m -> m.getDisplayOrder() != null ? m.getDisplayOrder() : 0)
                .max()
                .orElse(-1) + 1;
        media.setDisplayOrder(nextOrder);

        if (!hasPrimaryUpload) {
            clearPrimaryImages(existingImages);
            media.setIsPrimary(true);
        } else {
            media.setIsPrimary(false);
        }
        venueMediaRepository.save(media);
    }

    public String resolvePrimaryImageUrl(Long venueId) {
        return venueMediaRepository.findFirstByVenueIdAndMediaTypeAndIsPrimaryTrue(venueId, VenueMediaType.IMAGE)
                .or(() -> venueMediaRepository.findFirstByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.IMAGE))
                .map(VenueMedia::getMediaUrl)
                .orElse(null);
    }

    public String validateExternalImageUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("Image URL is required");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 2000) {
            throw new BadRequestException("Image URL must not exceed 2000 characters");
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Invalid image URL format");
        }
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BadRequestException("Only http:// and https:// image URLs are permitted");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new BadRequestException("Image URL must include a valid host");
        }
        return trimmed;
    }

    private void validatePanoramaDimensions(Integer width, Integer height) {
        if (width == null || height == null || width <= 0 || height <= 0) {
            throw new BadRequestException("Could not verify panorama image dimensions. Please upload a valid JPEG, PNG, or WEBP equirectangular panorama.");
        }
        double aspect = (double) width / (double) height;
        if (aspect < 1.80 || aspect > 2.20) {
            throw new BadRequestException(
                    "360° panoramas must use an equirectangular 2:1 aspect ratio (for example, 4096x2048). "
                    + "Uploaded image is " + width + "x" + height + ". Upload ordinary photos to the Venue Gallery instead."
            );
        }
    }

    @Transactional
    public void deleteAllMediaForVenue(Long venueId) {
        List<VenueMedia> mediaList = venueMediaRepository.findByVenueIdOrderByMediaTypeAscDisplayOrderAscIdAsc(venueId);
        for (VenueMedia media : mediaList) {
            String key = media.getSourceType() == VenueMediaSourceType.UPLOAD ? media.getStorageKey() : null;
            venueMediaRepository.delete(media);
            if (key != null) {
                mediaStorageService.deleteByStorageKey(key);
            }
        }
        venueMediaRepository.flush();
    }

    private void removeExistingPanorama(Long venueId) {
        List<VenueMedia> existing = venueMediaRepository
                .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(venueId, VenueMediaType.PANORAMA);
        for (VenueMedia old : existing) {
            String key = old.getSourceType() == VenueMediaSourceType.UPLOAD ? old.getStorageKey() : null;
            venueMediaRepository.delete(old);
            if (key != null) {
                mediaStorageService.deleteByStorageKey(key);
            }
        }
        venueMediaRepository.flush();
    }

    private void clearPrimaryImages(List<VenueMedia> images) {
        for (VenueMedia img : images) {
            if (Boolean.TRUE.equals(img.getIsPrimary())) {
                img.setIsPrimary(false);
                venueMediaRepository.save(img);
            }
        }
    }

    private String trimOrNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }
}
