package com.campus.booking.service;

import com.campus.booking.dto.AvailabilityCheckRequest;
import com.campus.booking.dto.AvailabilityResponse;
import com.campus.booking.dto.FeaturedVenuesRequest;
import com.campus.booking.dto.VenueRequest;
import com.campus.booking.dto.VenueResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.BookingStatus;
import com.campus.booking.entity.ChangeRequestStatus;
import com.campus.booking.entity.EventChangeRequest;
import com.campus.booking.entity.Venue;
import com.campus.booking.entity.VenueMedia;
import com.campus.booking.entity.VenueMediaSourceType;
import com.campus.booking.entity.VenueMediaType;
import com.campus.booking.entity.VenueType;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.EventChangeRequestRepository;
import com.campus.booking.repository.VenueMediaRepository;
import com.campus.booking.repository.VenueRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class VenueService {

    private final VenueRepository venueRepository;
    private final BookingRepository bookingRepository;
    private final VenueMediaRepository venueMediaRepository;
    private final VenueMediaService venueMediaService;
    private final BookingConflictChecker conflictChecker;
    private final EventChangeRequestRepository changeRequestRepository;

    private static final List<BookingStatus> ACTIVE_BOOKING_STATUSES =
            Arrays.asList(BookingStatus.PENDING, BookingStatus.APPROVED);

    @Autowired
    public VenueService(VenueRepository venueRepository,
                        BookingRepository bookingRepository,
                        VenueMediaRepository venueMediaRepository,
                        VenueMediaService venueMediaService,
                        BookingConflictChecker conflictChecker,
                        EventChangeRequestRepository changeRequestRepository) {
        this.venueRepository = venueRepository;
        this.bookingRepository = bookingRepository;
        this.venueMediaRepository = venueMediaRepository;
        this.venueMediaService = venueMediaService;
        this.conflictChecker = conflictChecker;
        this.changeRequestRepository = changeRequestRepository;
    }

    public VenueService(VenueRepository venueRepository,
                        BookingRepository bookingRepository,
                        VenueMediaRepository venueMediaRepository,
                        VenueMediaService venueMediaService,
                        BookingConflictChecker conflictChecker) {
        this(venueRepository, bookingRepository, venueMediaRepository, venueMediaService, conflictChecker, null);
    }

    private VenueResponse toVenueResponse(Venue venue) {
        VenueResponse res = VenueResponse.fromEntity(venue);
        if (res != null) {
            res.setImageUrl(venueMediaService.resolvePrimaryImageUrl(venue.getId()));
            if (venue.getHeroMediaId() != null) {
                venueMediaRepository.findByIdAndVenueId(venue.getHeroMediaId(), venue.getId())
                        .ifPresentOrElse(media -> {
                            res.setHeroMediaId(media.getId());
                            res.setHeroDisplayMode(media.getMediaType());
                            res.setHeroMediaUrl(media.getMediaUrl());
                            res.setHeroMediaCaption(media.getCaption());
                        }, () -> {
                            // Do not auto-substitute another photo when the selected hero asset is unavailable
                            res.setHeroMediaId(null);
                            res.setHeroDisplayMode(null);
                            res.setHeroMediaUrl(null);
                            res.setHeroMediaCaption(null);
                        });
            } else {
                res.setHeroMediaUrl(null);
                res.setHeroMediaCaption(null);
            }
        }
        return res;
    }

    @Transactional(readOnly = true)
    public List<VenueResponse> getAllActiveVenues() {
        return venueRepository.findAllByIsActiveTrueOrderByNameAsc()
                .stream()
                .map(this::toVenueResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<VenueResponse> getFeaturedActiveVenues() {
        return venueRepository.findAllByIsFeaturedTrueAndIsActiveTrueOrderByFeaturedOrderAscNameAsc()
                .stream()
                .map(this::toVenueResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public List<VenueResponse> updateFeaturedVenues(FeaturedVenuesRequest request) {
        if (request == null) {
            throw new BadRequestException("Featured venues payload cannot be null");
        }

        List<FeaturedVenuesRequest.FeaturedVenueItem> rawItems;
        boolean requireExplicitMedia;
        if (request.getItems() != null) {
            rawItems = request.getItems();
            requireExplicitMedia = true;
        } else if (request.getVenueIds() != null) {
            rawItems = request.getVenueIds().stream()
                    .map(id -> new FeaturedVenuesRequest.FeaturedVenueItem(id, null, null))
                    .collect(Collectors.toList());
            requireExplicitMedia = false;
        } else {
            throw new BadRequestException("Featured venues items or venueIds list is required");
        }

        java.util.Map<Long, FeaturedVenuesRequest.FeaturedVenueItem> orderedItemsByVenueId = new java.util.LinkedHashMap<>();
        for (FeaturedVenuesRequest.FeaturedVenueItem item : rawItems) {
            if (item == null || item.getVenueId() == null) {
                throw new BadRequestException("Venue ID in featured list cannot be null");
            }
            orderedItemsByVenueId.putIfAbsent(item.getVenueId(), item);
        }

        record ResolvedSelection(Venue venue, VenueMedia media) {}
        java.util.List<ResolvedSelection> resolved = new java.util.ArrayList<>();

        for (FeaturedVenuesRequest.FeaturedVenueItem item : orderedItemsByVenueId.values()) {
            Venue venue = venueRepository.findById(item.getVenueId())
                    .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + item.getVenueId()));
            if (!Boolean.TRUE.equals(venue.getIsActive())) {
                throw new BadRequestException("Inactive venue '" + venue.getName() + "' cannot be featured on the homepage hero");
            }

            VenueMedia selectedMedia = null;
            if (item.getMediaId() != null) {
                selectedMedia = venueMediaRepository.findByIdAndVenueId(item.getMediaId(), venue.getId())
                        .orElseThrow(() -> new BadRequestException("Selected media asset does not belong to venue '" + venue.getName() + "'"));

                if (item.getDisplayMode() != null && item.getDisplayMode() != selectedMedia.getMediaType()) {
                    throw new BadRequestException(
                            selectedMedia.getMediaType() == VenueMediaType.IMAGE
                                    ? "Standard photograph '" + venue.getName() + "' cannot be used as a 360° panorama"
                                    : "360° panorama asset cannot be configured as a standard photograph"
                    );
                }

                if (selectedMedia.getMediaType() == VenueMediaType.PANORAMA) {
                    validateSelectedPanorama(venue, selectedMedia);
                } else if (selectedMedia.getMediaUrl() == null || selectedMedia.getMediaUrl().isBlank()) {
                    throw new BadRequestException("Selected media URL is missing for '" + venue.getName() + "'");
                }
            } else if (requireExplicitMedia) {
                throw new BadRequestException("Please select an exact photograph or 360° panorama for venue '" + venue.getName() + "'");
            }

            resolved.add(new ResolvedSelection(venue, selectedMedia));
        }

        java.util.Set<Long> selectedVenueIds = orderedItemsByVenueId.keySet();
        List<Venue> allVenues = venueRepository.findAll();
        for (Venue existing : allVenues) {
            if (!selectedVenueIds.contains(existing.getId())
                    && (Boolean.TRUE.equals(existing.getIsFeatured())
                        || existing.getFeaturedOrder() != null
                        || existing.getHeroMediaId() != null
                        || existing.getHeroDisplayMode() != null)) {
                existing.setIsFeatured(false);
                existing.setFeaturedOrder(null);
                existing.setHeroMediaId(null);
                existing.setHeroDisplayMode(null);
                venueRepository.save(existing);
            }
        }

        int order = 0;
        for (ResolvedSelection sel : resolved) {
            Venue v = sel.venue();
            v.setIsFeatured(true);
            v.setFeaturedOrder(order++);
            if (sel.media() != null) {
                v.setHeroMediaId(sel.media().getId());
                v.setHeroDisplayMode(sel.media().getMediaType());
            } else {
                v.setHeroMediaId(null);
                v.setHeroDisplayMode(null);
            }
            venueRepository.save(v);
        }

        return getFeaturedActiveVenues();
    }

    private void validateSelectedPanorama(Venue venue, VenueMedia media) {
        if (media.getMediaUrl() == null || media.getMediaUrl().isBlank()) {
            throw new BadRequestException("Selected 360° panorama URL is unavailable for '" + venue.getName() + "'");
        }
        if (media.getSourceType() == VenueMediaSourceType.URL) {
            venueMediaService.validateExternalImageUrl(media.getMediaUrl());
            return;
        }
        if (media.getSourceType() == VenueMediaSourceType.UPLOAD) {
            Integer w = media.getWidth();
            Integer h = media.getHeight();
            if (w != null && h != null && w > 0 && h > 0) {
                double aspect = (double) w / (double) h;
                if (aspect < 1.80 || aspect > 2.20) {
                    throw new BadRequestException("Selected asset for '" + venue.getName() + "' is not a valid 2:1 equirectangular 360° panorama.");
                }
            }
        }
    }

    @Transactional(readOnly = true)
    public List<VenueResponse> getVenuesByType(VenueType type) {
        return venueRepository.findByTypeAndIsActiveTrueOrderByNameAsc(type)
                .stream()
                .map(this::toVenueResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<VenueResponse> getAllVenuesAdmin() {
        return venueRepository.findAllByOrderByNameAsc()
                .stream()
                .map(this::toVenueResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public VenueResponse getVenueById(Long id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + id));
        return toVenueResponse(venue);
    }

    @Transactional
    public VenueResponse createVenue(VenueRequest req) {
        String cleanName = req.getName().trim();
        if (venueRepository.existsByNameIgnoreCase(cleanName)) {
            throw new BadRequestException("A venue with name '" + cleanName + "' already exists");
        }

        Venue venue = new Venue(
                cleanName,
                req.getType(),
                req.getBuilding().trim(),
                req.getFloor().trim(),
                req.getRoomNumber() != null ? req.getRoomNumber().trim() : null,
                req.getCapacity(),
                req.getDescription() != null ? req.getDescription().trim() : null,
                req.getEquipment() != null ? req.getEquipment().trim() : null,
                req.getBookingInstructions() != null ? req.getBookingInstructions().trim() : null
        );
        if (req.getIsActive() != null) {
            venue.setIsActive(req.getIsActive());
        }

        Venue saved = venueRepository.save(venue);
        venueMediaService.syncLegacyImageUrl(saved, req.getImageUrl());
        return toVenueResponse(saved);
    }

    @Transactional
    public VenueResponse updateVenue(Long id, VenueRequest req) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + id));

        String cleanName = req.getName().trim();
        if (!venue.getName().equalsIgnoreCase(cleanName) &&
                venueRepository.existsByNameIgnoreCase(cleanName)) {
            throw new BadRequestException("Another venue already has the name '" + cleanName + "'");
        }

        venue.setName(cleanName);
        venue.setType(req.getType());
        venue.setBuilding(req.getBuilding().trim());
        venue.setFloor(req.getFloor().trim());
        venue.setRoomNumber(req.getRoomNumber() != null ? req.getRoomNumber().trim() : null);
        venue.setCapacity(req.getCapacity());
        venue.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);
        venue.setEquipment(req.getEquipment() != null ? req.getEquipment().trim() : null);
        venue.setBookingInstructions(req.getBookingInstructions() != null ? req.getBookingInstructions().trim() : null);
        if (req.getIsActive() != null) {
            venue.setIsActive(req.getIsActive());
        }

        Venue updated = venueRepository.save(venue);
        venueMediaService.syncLegacyImageUrl(updated, req.getImageUrl());
        return toVenueResponse(updated);
    }

    @Transactional
    public VenueResponse toggleActive(Long id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + id));

        boolean nextActive = !Boolean.TRUE.equals(venue.getIsActive());
        venue.setIsActive(nextActive);
        if (!nextActive) {
            venue.setIsFeatured(false);
            venue.setFeaturedOrder(null);
            venue.setHeroMediaId(null);
            venue.setHeroDisplayMode(null);
        }
        Venue updated = venueRepository.save(venue);
        return toVenueResponse(updated);
    }

    @Transactional
    public void deleteVenueSafe(Long id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + id));

        // 1. Cancel any active (PENDING / APPROVED) bookings and preserve their venue snapshots
        List<Booking> activeBookings = bookingRepository.findByVenueIdAndStatusIn(
                id, Arrays.asList(BookingStatus.PENDING, BookingStatus.APPROVED));

        for (Booking b : activeBookings) {
            b.setStatus(BookingStatus.CANCELLED);
            b.setRejectionReason("Venue '" + venue.getName() + "' was deleted by administration.");
            bookingRepository.save(b);
        }

        // 2. Reject any pending change requests targeting this venue cleanly
        if (changeRequestRepository != null) {
            List<EventChangeRequest> pendingRequests =
                    changeRequestRepository.findByStatusAndReferencingVenue(ChangeRequestStatus.PENDING, id);
            for (EventChangeRequest cr : pendingRequests) {
                cr.setStatus(ChangeRequestStatus.REJECTED);
                cr.setReviewRemarks("Venue '" + venue.getName() + "' was deleted by administration.");
                cr.setReviewedAt(java.time.LocalDateTime.now());
                changeRequestRepository.save(cr);
            }
            changeRequestRepository.detachDeletedCurrentVenue(id, venue.getName());
            changeRequestRepository.detachDeletedProposedVenue(id, venue.getName(), venue.getCapacity());
        }

        // 3. Preserve historical booking venue snapshots and detach FK references before deleting venue
        bookingRepository.detachDeletedVenue(
                id,
                venue.getName(),
                venue.getType(),
                venue.getLocationSummary(),
                venue.getCapacity()
        );

        // 4. Clean up uploaded media files and metadata, then permanently delete the venue
        venueMediaService.deleteAllMediaForVenue(id);
        venueRepository.delete(venue);
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse checkAvailability(AvailabilityCheckRequest req) {
        boolean isWholeDay = Boolean.TRUE.equals(req.getWholeDay());
        java.time.LocalTime effectiveStart;
        java.time.LocalTime effectiveEnd;

        if (isWholeDay) {
            if (req.getEventDate() == null || !req.getEventDate().isAfter(java.time.LocalDate.now())) {
                throw new BadRequestException("Whole Day bookings are only permitted for future dates");
            }
            effectiveStart = java.time.LocalTime.of(0, 0);
            effectiveEnd = java.time.LocalTime.of(23, 59, 59);
        } else {
            if (req.getStartTime() == null || req.getEndTime() == null) {
                throw new BadRequestException("Start time and end time are required");
            }
            if (!req.getStartTime().isBefore(req.getEndTime())) {
                throw new BadRequestException("Start time must be before end time");
            }
            if (req.getStartTime().plusMinutes(15).isAfter(req.getEndTime())) {
                throw new BadRequestException("Booking duration must be at least 15 minutes");
            }
            effectiveStart = req.getStartTime();
            effectiveEnd = req.getEndTime();
        }

        Long venueId = req.getResolvedVenueId();
        if (venueId == null) {
            throw new BadRequestException("Venue ID is required");
        }

        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + venueId));

        if (!Boolean.TRUE.equals(venue.getIsActive())) {
            AvailabilityResponse res = new AvailabilityResponse();
            res.setAvailable(false);
            res.setMessage("Venue is currently deactivated or under maintenance");
            res.setVenueId(venue.getId());
            res.setVenueName(venue.getName());
            res.setEventDate(req.getEventDate());
            res.setStartTime(effectiveStart);
            res.setEndTime(effectiveEnd);
            return res;
        }

        BookingConflictChecker.ConflictEvaluation eval = conflictChecker.evaluate(
                venue.getId(),
                req.getEventDate(),
                effectiveStart,
                effectiveEnd,
                isWholeDay,
                ACTIVE_BOOKING_STATUSES,
                req.getExcludeBookingId()
        );

        List<AvailabilityResponse.BookedSlotDto> bookedSlots = eval.activeDayBookings().stream()
                .map(b -> new AvailabilityResponse.BookedSlotDto(
                        b.getStartTime(),
                        b.getEndTime(),
                        b.getTitle(),
                        b.getStatus().name()
                ))
                .collect(Collectors.toList());

        AvailabilityResponse res = new AvailabilityResponse();
        res.setAvailable(!eval.hasConflict());
        res.setMessage(eval.message());
        res.setBufferConflict(eval.bufferConflict());
        res.setEarliestAvailableStartTime(eval.hasConflict() ? eval.earliestAvailableStartTime() : null);
        res.setVenueId(venue.getId());
        res.setVenueName(venue.getName());
        res.setEventDate(req.getEventDate());
        res.setStartTime(effectiveStart);
        res.setEndTime(effectiveEnd);
        res.setBookedSlots(bookedSlots);

        return res;
    }
}
