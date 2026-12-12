package com.campus.booking.service;

import com.campus.booking.dto.*;
import com.campus.booking.entity.*;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.BookingConflictException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.EventChangeRequestRepository;
import com.campus.booking.repository.VenueRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@SuppressWarnings("null")
public class BookingLifecycleService {

    private static final List<BookingStatus> BLOCKING_STATUSES =
            Arrays.asList(BookingStatus.PENDING, BookingStatus.APPROVED);

    private final BookingRepository bookingRepository;
    private final VenueRepository venueRepository;
    private final EventChangeRequestRepository changeRequestRepository;
    private final EventHistoryService eventHistoryService;
    private final NotificationService notificationService;

    public BookingLifecycleService(BookingRepository bookingRepository,
                                   VenueRepository venueRepository,
                                   EventChangeRequestRepository changeRequestRepository,
                                   EventHistoryService eventHistoryService,
                                   NotificationService notificationService) {
        this.bookingRepository = bookingRepository;
        this.venueRepository = venueRepository;
        this.changeRequestRepository = changeRequestRepository;
        this.eventHistoryService = eventHistoryService;
        this.notificationService = notificationService;
    }

    @Transactional
    public BookingResponse updateNonResourceDetails(Long bookingId, BookingDetailsUpdateRequest req, User currentUser) {
        Booking booking = bookingRepository.findByIdWithLock(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));

        if (!booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You can only edit details of your own events");
        }

        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.REJECTED) {
            throw new BadRequestException("Cannot edit a cancelled or rejected event");
        }

        if (isPastCompletedEvent(booking)) {
            throw new BadRequestException("Completed past events cannot be edited");
        }

        String oldSummary = formatDetailsSummary(booking);

        booking.setTitle(req.getTitle().trim());
        booking.setPurpose(trimOrNull(req.getPurpose()));
        booking.setEquipmentRequirements(trimOrNull(req.getEquipmentRequirements()));
        booking.setSetupRequirements(trimOrNull(req.getSetupRequirements()));
        booking.setAdditionalRemarks(trimOrNull(req.getAdditionalRemarks()));

        Booking saved = bookingRepository.save(booking);
        String newSummary = formatDetailsSummary(saved);

        eventHistoryService.record(
                saved,
                "DETAILS_EDITED",
                oldSummary,
                newSummary,
                currentUser,
                "Event details updated by faculty organiser"
        );

        return enrichBookingResponse(saved);
    }

    @Transactional
    public EventChangeRequestResponse submitChangeRequest(Long bookingId, EventChangeRequestCreateDto req, User currentUser) {
        Booking booking = bookingRepository.findByIdWithLock(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));

        if (!booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You can only submit change requests for your own events");
        }

        if (booking.getStatus() != BookingStatus.APPROVED) {
            throw new BadRequestException("Change requests can only be submitted for approved events");
        }

        if (isPastCompletedEvent(booking)) {
            throw new BadRequestException("Cannot submit a change request for an already completed event");
        }

        if (changeRequestRepository.existsByBookingIdAndRequestTypeAndStatus(bookingId, ChangeRequestType.CANCELLATION, ChangeRequestStatus.PENDING)) {
            throw new BadRequestException("A cancellation request is already pending for this event");
        }

        if (changeRequestRepository.existsByBookingIdAndRequestTypeAndStatus(bookingId, req.getRequestType(), ChangeRequestStatus.PENDING)) {
            throw new BadRequestException("A pending " + formatRequestType(req.getRequestType()) + " request already exists for this event");
        }

        EventChangeRequest cr = new EventChangeRequest();
        cr.setBooking(booking);
        cr.setRequestedBy(currentUser);
        cr.setRequestType(req.getRequestType());
        cr.setStatus(ChangeRequestStatus.PENDING);

        cr.setCurrentVenue(booking.getVenue());
        cr.setCurrentEventDate(booking.getEventDate());
        cr.setCurrentStartTime(booking.getStartTime());
        cr.setCurrentEndTime(booking.getEndTime());
        cr.setCurrentAttendees(booking.getAttendees());
        cr.setReason(req.getReason().trim());
        cr.setRemarks(trimOrNull(req.getRemarks()));

        if (req.getRequestType() != ChangeRequestType.CANCELLATION) {
            Venue targetVenue = req.getProposedVenueId() != null
                    ? venueRepository.findById(req.getProposedVenueId())
                        .orElseThrow(() -> new ResourceNotFoundException("Proposed venue not found with ID: " + req.getProposedVenueId()))
                    : booking.getVenue();

            LocalDate targetDate = req.getProposedEventDate() != null ? req.getProposedEventDate() : booking.getEventDate();
            LocalTime targetStart = req.getProposedStartTime() != null ? req.getProposedStartTime() : booking.getStartTime();
            LocalTime targetEnd = req.getProposedEndTime() != null ? req.getProposedEndTime() : booking.getEndTime();
            Integer targetAttendees = req.getProposedAttendees() != null ? req.getProposedAttendees() : booking.getAttendees();

            validateSlotAndCapacity(targetVenue, targetDate, targetStart, targetEnd, targetAttendees);

            boolean anythingChanged = !Objects.equals(targetVenue.getId(), booking.getVenue().getId())
                    || !Objects.equals(targetDate, booking.getEventDate())
                    || !Objects.equals(targetStart, booking.getStartTime())
                    || !Objects.equals(targetEnd, booking.getEndTime())
                    || !Objects.equals(targetAttendees, booking.getAttendees());

            if (!anythingChanged) {
                throw new BadRequestException("Proposed venue, date, time, or attendees must differ from the current booking");
            }

            long overlaps = bookingRepository.countOverlappingBookingsExcluding(
                    targetVenue.getId(),
                    targetDate,
                    targetStart,
                    targetEnd,
                    BLOCKING_STATUSES,
                    booking.getId()
            );

            if (overlaps > 0) {
                throw new BookingConflictException("The proposed venue and time slot already has an overlapping booking");
            }

            cr.setProposedVenue(targetVenue);
            cr.setProposedEventDate(targetDate);
            cr.setProposedStartTime(targetStart);
            cr.setProposedEndTime(targetEnd);
            cr.setProposedAttendees(targetAttendees);
        }

        EventChangeRequest saved = changeRequestRepository.save(cr);

        String actionType = switch (req.getRequestType()) {
            case POSTPONEMENT -> "POSTPONEMENT_REQUESTED";
            case VENUE_CHANGE -> "VENUE_CHANGE_REQUESTED";
            case TIME_CHANGE -> "TIME_CHANGE_REQUESTED";
            case ATTENDANCE_CHANGE -> "ATTENDANCE_CHANGE_REQUESTED";
            case CANCELLATION -> "CANCELLATION_REQUESTED";
        };

        String prevSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees());
        String propSlot = req.getRequestType() == ChangeRequestType.CANCELLATION
                ? "Event Cancellation Requested"
                : formatSlotSummary(cr.getProposedVenue(), cr.getProposedEventDate(), cr.getProposedStartTime(), cr.getProposedEndTime(), cr.getProposedAttendees());

        eventHistoryService.record(
                booking,
                actionType,
                prevSlot,
                propSlot,
                currentUser,
                cr.getReason()
        );

        String notifTitle = formatRequestType(req.getRequestType()) + " Request: " + booking.getTitle();
        String notifMsg = currentUser.getFullName() + " requested " + formatRequestType(req.getRequestType()).toLowerCase()
                + " for " + booking.getBookingReference() + ". Reason: " + cr.getReason();
        notificationService.notifyAdmins(booking, notifTitle, notifMsg, actionType);

        return toEnrichedChangeRequestResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<EventChangeRequestResponse> getBookingChangeRequests(Long bookingId, User currentUser, boolean isAdmin) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));

        if (!isAdmin && !booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view change requests for this event");
        }

        return changeRequestRepository.findByBookingIdOrderByCreatedAtDesc(bookingId)
                .stream()
                .map(this::toEnrichedChangeRequestResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EventChangeRequestResponse> getMyChangeRequests(User currentUser) {
        return changeRequestRepository.findByRequestedByIdOrderByCreatedAtDesc(currentUser.getId())
                .stream()
                .map(this::toEnrichedChangeRequestResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EventChangeRequestResponse> getAdminChangeRequests(ChangeRequestStatus statusFilter) {
        List<EventChangeRequest> list = statusFilter != null
                ? changeRequestRepository.findByStatusOrderByCreatedAtDesc(statusFilter)
                : changeRequestRepository.findAllByOrderByCreatedAtDesc();

        return list.stream()
                .map(this::toEnrichedChangeRequestResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public EventChangeRequestResponse reviewChangeRequest(Long requestId, ChangeRequestReviewDto dto, User adminUser) {
        if (adminUser == null || !"ROLE_ADMIN".equals(adminUser.getRole())) {
            throw new AccessDeniedException("Only administrators can approve or reject event change requests");
        }

        EventChangeRequest cr = changeRequestRepository.findByIdWithLock(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Change request not found with ID: " + requestId));

        if (cr.getStatus() != ChangeRequestStatus.PENDING) {
            throw new BadRequestException("This change request has already been processed (" + cr.getStatus() + ")");
        }

        Booking booking = bookingRepository.findByIdWithLock(cr.getBooking().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.REJECTED) {
            throw new BadRequestException("Cannot process a change request because the underlying booking is " + booking.getStatus());
        }

        if (dto.getStatus() == ChangeRequestStatus.REJECTED) {
            if (dto.getReviewRemarks() == null || dto.getReviewRemarks().trim().isBlank()) {
                throw new BadRequestException("A rejection reason is required when rejecting a change request");
            }
            cr.setStatus(ChangeRequestStatus.REJECTED);
            cr.setReviewedBy(adminUser);
            cr.setReviewRemarks(dto.getReviewRemarks().trim());
            cr.setReviewedAt(LocalDateTime.now());
            EventChangeRequest saved = changeRequestRepository.save(cr);

            String rejectAction = cr.getRequestType() == ChangeRequestType.CANCELLATION
                    ? "CANCELLATION_REJECTED"
                    : "CHANGE_REJECTED";
            eventHistoryService.record(
                    booking,
                    rejectAction,
                    formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees()),
                    "Original booking preserved",
                    adminUser,
                    cr.getReviewRemarks()
            );

            notificationService.notifyUser(
                    booking.getUser(),
                    booking,
                    formatRequestType(cr.getRequestType()) + " Request Rejected",
                    "Your " + formatRequestType(cr.getRequestType()).toLowerCase() + " request for \"" + booking.getTitle()
                            + "\" (" + booking.getBookingReference() + ") was rejected. Reason: " + cr.getReviewRemarks(),
                    rejectAction
            );

            return toEnrichedChangeRequestResponse(saved);
        }

        if (dto.getStatus() != ChangeRequestStatus.APPROVED) {
            throw new BadRequestException("Review decision must be APPROVED or REJECTED");
        }

        // APPROVED path
        if (cr.getRequestType() == ChangeRequestType.CANCELLATION) {
            String prevSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees());
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);

            cr.setStatus(ChangeRequestStatus.APPROVED);
            cr.setReviewedBy(adminUser);
            cr.setReviewRemarks(trimOrNull(dto.getReviewRemarks()) != null ? dto.getReviewRemarks().trim() : "Cancellation approved");
            cr.setReviewedAt(LocalDateTime.now());
            EventChangeRequest saved = changeRequestRepository.save(cr);

            closeOtherPendingRequests(booking.getId(), cr.getId(), adminUser);

            eventHistoryService.record(
                    booking,
                    "EVENT_CANCELLED",
                    prevSlot,
                    "Status: CANCELLED",
                    adminUser,
                    cr.getReason()
            );

            notificationService.notifyUser(
                    booking.getUser(),
                    booking,
                    "Event Cancellation Approved",
                    "Your cancellation request for \"" + booking.getTitle() + "\" (" + booking.getBookingReference() + ") has been approved.",
                    "EVENT_CANCELLED"
            );

            return toEnrichedChangeRequestResponse(saved);
        }

        // Resource modification (POSTPONEMENT / VENUE_CHANGE / TIME_CHANGE / ATTENDANCE_CHANGE)
        Venue targetVenue = venueRepository.findByIdWithLock(cr.getProposedVenue().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Proposed venue no longer exists"));

        validateSlotAndCapacity(targetVenue, cr.getProposedEventDate(), cr.getProposedStartTime(), cr.getProposedEndTime(), cr.getProposedAttendees());

        long overlaps = bookingRepository.countOverlappingBookingsExcluding(
                targetVenue.getId(),
                cr.getProposedEventDate(),
                cr.getProposedStartTime(),
                cr.getProposedEndTime(),
                BLOCKING_STATUSES,
                booking.getId()
        );

        if (overlaps > 0) {
            throw new BookingConflictException("Cannot approve: the requested venue and time slot is no longer available. Original booking remains intact.");
        }

        String previousSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees());

        booking.setVenue(targetVenue);
        booking.setEventDate(cr.getProposedEventDate());
        booking.setStartTime(cr.getProposedStartTime());
        booking.setEndTime(cr.getProposedEndTime());
        booking.setAttendees(cr.getProposedAttendees());
        booking.setApprovedBy(adminUser);
        bookingRepository.save(booking);

        String newSlot = formatSlotSummary(targetVenue, cr.getProposedEventDate(), cr.getProposedStartTime(), cr.getProposedEndTime(), cr.getProposedAttendees());

        cr.setStatus(ChangeRequestStatus.APPROVED);
        cr.setReviewedBy(adminUser);
        cr.setReviewRemarks(trimOrNull(dto.getReviewRemarks()) != null ? dto.getReviewRemarks().trim() : "Change approved");
        cr.setReviewedAt(LocalDateTime.now());
        EventChangeRequest saved = changeRequestRepository.save(cr);

        String historyAction = switch (cr.getRequestType()) {
            case POSTPONEMENT -> "EVENT_RESCHEDULED";
            case VENUE_CHANGE -> "VENUE_CHANGED";
            case TIME_CHANGE -> "EVENT_RESCHEDULED";
            default -> "CHANGE_APPROVED";
        };

        eventHistoryService.record(
                booking,
                historyAction,
                previousSlot,
                newSlot,
                adminUser,
                cr.getReason()
        );

        notificationService.notifyUser(
                booking.getUser(),
                booking,
                formatRequestType(cr.getRequestType()) + " Approved",
                "Your " + formatRequestType(cr.getRequestType()).toLowerCase() + " request for \"" + booking.getTitle()
                        + "\" (" + booking.getBookingReference() + ") has been approved. Updated schedule: " + newSlot,
                historyAction
        );

        return toEnrichedChangeRequestResponse(saved);
    }

    @Transactional
    public BookingResponse adminDirectManage(Long bookingId, AdminDirectBookingUpdateRequest req, User adminUser) {
        if (adminUser == null || !"ROLE_ADMIN".equals(adminUser.getRole())) {
            throw new AccessDeniedException("Only administrators can directly modify bookings");
        }

        Booking booking = bookingRepository.findByIdWithLock(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));

        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.REJECTED) {
            throw new BadRequestException("Cannot modify a cancelled or rejected booking");
        }

        Venue targetVenue = venueRepository.findByIdWithLock(req.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + req.getVenueId()));

        validateSlotAndCapacity(targetVenue, req.getEventDate(), req.getStartTime(), req.getEndTime(), req.getAttendees());

        long overlaps = bookingRepository.countOverlappingBookingsExcluding(
                targetVenue.getId(),
                req.getEventDate(),
                req.getStartTime(),
                req.getEndTime(),
                BLOCKING_STATUSES,
                booking.getId()
        );

        if (overlaps > 0) {
            throw new BookingConflictException("Cannot update event: target venue already has a conflicting booking in this time slot");
        }

        String previousSnapshot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees())
                + " | Title: " + booking.getTitle();

        booking.setTitle(req.getTitle().trim());
        booking.setPurpose(trimOrNull(req.getPurpose()));
        booking.setVenue(targetVenue);
        booking.setEventDate(req.getEventDate());
        booking.setStartTime(req.getStartTime());
        booking.setEndTime(req.getEndTime());
        booking.setAttendees(req.getAttendees());
        booking.setEquipmentRequirements(trimOrNull(req.getEquipmentRequirements()));
        booking.setSetupRequirements(trimOrNull(req.getSetupRequirements()));
        booking.setAdditionalRemarks(trimOrNull(req.getAdditionalRemarks()));

        Booking saved = bookingRepository.save(booking);

        String newSnapshot = formatSlotSummary(saved.getVenue(), saved.getEventDate(), saved.getStartTime(), saved.getEndTime(), saved.getAttendees())
                + " | Title: " + saved.getTitle();

        eventHistoryService.record(
                saved,
                "ADMIN_DIRECT_EDIT",
                previousSnapshot,
                newSnapshot,
                adminUser,
                req.getReason().trim()
        );

        notificationService.notifyUser(
                saved.getUser(),
                saved,
                "Event Updated by Administrator",
                "Administrator updated \"" + saved.getTitle() + "\" (" + saved.getBookingReference() + "): " + newSnapshot
                        + ". Reason: " + req.getReason().trim(),
                "ADMIN_DIRECT_EDIT"
        );

        return enrichBookingResponse(saved);
    }

    @Transactional
    public void closeAllPendingRequestsForBooking(Long bookingId, User actor, String remark) {
        List<EventChangeRequest> pending = changeRequestRepository.findByBookingIdAndStatus(bookingId, ChangeRequestStatus.PENDING);
        for (EventChangeRequest r : pending) {
            r.setStatus(ChangeRequestStatus.CANCELLED);
            r.setReviewedBy(actor);
            r.setReviewRemarks(remark);
            r.setReviewedAt(LocalDateTime.now());
            changeRequestRepository.save(r);
        }
    }

    public BookingResponse enrichBookingResponse(Booking b) {
        BookingResponse res = BookingResponse.fromEntity(b);
        List<EventChangeRequest> pending = changeRequestRepository.findByBookingIdAndStatus(b.getId(), ChangeRequestStatus.PENDING);
        res.setHasPendingChangeRequest(!pending.isEmpty());
        if (!pending.isEmpty()) {
            res.setPendingRequestType(pending.get(0).getRequestType().name());
        }
        return res;
    }

    private void closeOtherPendingRequests(Long bookingId, Long approvedRequestId, User adminUser) {
        List<EventChangeRequest> pending = changeRequestRepository.findByBookingIdAndStatus(bookingId, ChangeRequestStatus.PENDING);
        for (EventChangeRequest other : pending) {
            if (!other.getId().equals(approvedRequestId)) {
                other.setStatus(ChangeRequestStatus.CANCELLED);
                other.setReviewedBy(adminUser);
                other.setReviewRemarks("Automatically closed because the event was cancelled");
                other.setReviewedAt(LocalDateTime.now());
                changeRequestRepository.save(other);
            }
        }
    }

    private EventChangeRequestResponse toEnrichedChangeRequestResponse(EventChangeRequest r) {
        EventChangeRequestResponse dto = EventChangeRequestResponse.fromEntity(r);
        if (r.getStatus() == ChangeRequestStatus.PENDING && r.getRequestType() != ChangeRequestType.CANCELLATION && r.getProposedVenue() != null) {
            if (!Boolean.TRUE.equals(r.getProposedVenue().getIsActive())) {
                dto.setProposedSlotAvailable(false);
                dto.setAvailabilityMessage("Proposed venue is currently inactive");
            } else if (r.getProposedAttendees() != null && r.getProposedAttendees() > r.getProposedVenue().getCapacity()) {
                dto.setProposedSlotAvailable(false);
                dto.setAvailabilityMessage("Expected attendees (" + r.getProposedAttendees() + ") exceeds venue capacity (" + r.getProposedVenue().getCapacity() + ")");
            } else {
                long overlaps = bookingRepository.countOverlappingBookingsExcluding(
                        r.getProposedVenue().getId(),
                        r.getProposedEventDate(),
                        r.getProposedStartTime(),
                        r.getProposedEndTime(),
                        BLOCKING_STATUSES,
                        r.getBooking().getId()
                );
                dto.setProposedSlotAvailable(overlaps == 0);
                dto.setAvailabilityMessage(overlaps == 0
                        ? "Proposed slot is available"
                        : "Conflict detected: another booking overlaps this slot");
            }
        }
        return dto;
    }

    private void validateSlotAndCapacity(Venue venue, LocalDate date, LocalTime startTime, LocalTime endTime, Integer attendees) {
        if (!Boolean.TRUE.equals(venue.getIsActive())) {
            throw new BadRequestException("The selected venue is currently inactive or under maintenance");
        }
        if (startTime == null || endTime == null || !startTime.isBefore(endTime)) {
            throw new BadRequestException("Start time must be strictly earlier than end time");
        }
        if (startTime.plusMinutes(15).isAfter(endTime)) {
            throw new BadRequestException("Event duration must be at least 15 minutes");
        }
        LocalDate today = LocalDate.now();
        if (date == null || date.isBefore(today)) {
            throw new BadRequestException("Event date cannot be in the past");
        }
        if (date.isEqual(today) && startTime.isBefore(LocalTime.now())) {
            throw new BadRequestException("Event start time cannot be in the past today");
        }
        if (attendees == null || attendees < 1) {
            throw new BadRequestException("Expected attendees must be at least 1");
        }
        if (attendees > venue.getCapacity()) {
            throw new BadRequestException("Expected attendees (" + attendees + ") exceeds venue capacity (" + venue.getCapacity() + " seats)");
        }
    }

    private boolean isPastCompletedEvent(Booking booking) {
        LocalDate today = LocalDate.now();
        if (booking.getEventDate().isBefore(today)) {
            return true;
        }
        return booking.getEventDate().isEqual(today) && booking.getEndTime().isBefore(LocalTime.now());
    }

    private String formatSlotSummary(Venue v, LocalDate d, LocalTime s, LocalTime e, Integer attendees) {
        String venueName = v != null ? v.getName() : "N/A";
        return venueName + " on " + d + " (" + s + " - " + e + "), " + attendees + " attendees";
    }

    private String formatDetailsSummary(Booking b) {
        return "Title: " + b.getTitle() + (b.getPurpose() != null ? " | Purpose: " + b.getPurpose() : "");
    }

    private String formatRequestType(ChangeRequestType type) {
        return switch (type) {
            case POSTPONEMENT -> "Postponement";
            case VENUE_CHANGE -> "Venue Change";
            case TIME_CHANGE -> "Date/Time Change";
            case ATTENDANCE_CHANGE -> "Attendance Change";
            case CANCELLATION -> "Cancellation";
        };
    }

    private String trimOrNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }
}
