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
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class BookingLifecycleService {

    private static final List<BookingStatus> BLOCKING_STATUSES =
            Arrays.asList(BookingStatus.PENDING, BookingStatus.APPROVED);

    private final BookingRepository bookingRepository;
    private final VenueRepository venueRepository;
    private final EventChangeRequestRepository changeRequestRepository;
    private final EventHistoryService eventHistoryService;
    private final NotificationService notificationService;
    private final BookingConflictChecker conflictChecker;

    public BookingLifecycleService(BookingRepository bookingRepository,
                                   VenueRepository venueRepository,
                                   EventChangeRequestRepository changeRequestRepository,
                                   EventHistoryService eventHistoryService,
                                   NotificationService notificationService,
                                   BookingConflictChecker conflictChecker) {
        this.bookingRepository = bookingRepository;
        this.venueRepository = venueRepository;
        this.changeRequestRepository = changeRequestRepository;
        this.eventHistoryService = eventHistoryService;
        this.notificationService = notificationService;
        this.conflictChecker = conflictChecker;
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

        if (!"ROLE_ADMIN".equalsIgnoreCase(currentUser.getRole())) {
            String venueName = saved.getEffectiveVenueName() != null ? saved.getEffectiveVenueName() : "Campus Venue";
            notificationService.notifyAdmins(
                    saved,
                    "Event Details Updated: " + saved.getTitle(),
                    currentUser.getFullName() + " updated event details for " + saved.getBookingReference()
                            + " (" + venueName + "). Updated details: " + newSummary,
                    "DETAILS_EDITED"
            );
        }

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

        if (booking.getVenue() == null) {
            throw new BadRequestException("Cannot submit a change request because the booking's venue was deleted");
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
        cr.setCurrentWholeDay(Boolean.TRUE.equals(booking.getWholeDay()));
        cr.setReason(req.getReason().trim());
        cr.setRemarks(trimOrNull(req.getRemarks()));

        if (req.getRequestType() != ChangeRequestType.CANCELLATION) {
            Venue targetVenue = req.getProposedVenueId() != null
                    ? venueRepository.findById(req.getProposedVenueId())
                        .orElseThrow(() -> new ResourceNotFoundException("Proposed venue not found with ID: " + req.getProposedVenueId()))
                    : booking.getVenue();

            boolean targetWholeDay = req.getProposedWholeDay() != null
                    ? Boolean.TRUE.equals(req.getProposedWholeDay())
                    : Boolean.TRUE.equals(booking.getWholeDay());

            LocalDate targetDate = req.getProposedEventDate() != null ? req.getProposedEventDate() : booking.getEventDate();
            LocalTime targetStart = targetWholeDay
                    ? LocalTime.MIDNIGHT
                    : (req.getProposedStartTime() != null ? req.getProposedStartTime() : booking.getStartTime());
            LocalTime targetEnd = targetWholeDay
                    ? LocalTime.of(23, 59, 59)
                    : (req.getProposedEndTime() != null ? req.getProposedEndTime() : booking.getEndTime());
            Integer targetAttendees = req.getProposedAttendees() != null ? req.getProposedAttendees() : booking.getAttendees();

            validateSlotAndCapacity(targetVenue, targetDate, targetStart, targetEnd, targetAttendees, targetWholeDay);

            boolean anythingChanged = !Objects.equals(targetVenue.getId(), booking.getVenue().getId())
                    || !Objects.equals(targetDate, booking.getEventDate())
                    || !Objects.equals(targetWholeDay, Boolean.TRUE.equals(booking.getWholeDay()))
                    || !Objects.equals(targetStart, booking.getStartTime())
                    || !Objects.equals(targetEnd, booking.getEndTime())
                    || !Objects.equals(targetAttendees, booking.getAttendees());

            if (!anythingChanged) {
                throw new BadRequestException("Proposed venue, date, time, or attendees must differ from the current booking");
            }

            BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                    targetVenue.getId(),
                    targetDate,
                    targetStart,
                    targetEnd,
                    targetWholeDay,
                    BLOCKING_STATUSES,
                    booking.getId()
            );

            if (conflict.hasConflict()) {
                throw new BookingConflictException(conflict.message());
            }

            cr.setProposedVenue(targetVenue);
            cr.setProposedEventDate(targetDate);
            cr.setProposedStartTime(targetStart);
            cr.setProposedEndTime(targetEnd);
            cr.setProposedAttendees(targetAttendees);
            cr.setProposedWholeDay(targetWholeDay);
        }

        EventChangeRequest saved = changeRequestRepository.save(cr);

        String actionType = switch (req.getRequestType()) {
            case POSTPONEMENT -> "POSTPONEMENT_REQUESTED";
            case VENUE_CHANGE -> "VENUE_CHANGE_REQUESTED";
            case TIME_CHANGE -> "TIME_CHANGE_REQUESTED";
            case ATTENDANCE_CHANGE -> "ATTENDANCE_CHANGE_REQUESTED";
            case CANCELLATION -> "CANCELLATION_REQUESTED";
        };

        String prevSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), Boolean.TRUE.equals(booking.getWholeDay()));
        String propSlot = req.getRequestType() == ChangeRequestType.CANCELLATION
                ? "Event Cancellation Requested"
                : formatSlotSummary(cr.getProposedVenue(), cr.getProposedEventDate(), cr.getProposedStartTime(), cr.getProposedEndTime(), cr.getProposedAttendees(), Boolean.TRUE.equals(cr.getProposedWholeDay()));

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
                    formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), Boolean.TRUE.equals(booking.getWholeDay())),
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
            String prevSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), Boolean.TRUE.equals(booking.getWholeDay()));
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

        boolean targetWholeDay = Boolean.TRUE.equals(cr.getProposedWholeDay());
        LocalTime targetStart = targetWholeDay ? LocalTime.MIDNIGHT : cr.getProposedStartTime();
        LocalTime targetEnd = targetWholeDay ? LocalTime.of(23, 59, 59) : cr.getProposedEndTime();

        validateSlotAndCapacity(targetVenue, cr.getProposedEventDate(), targetStart, targetEnd, cr.getProposedAttendees(), targetWholeDay);

        BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                targetVenue.getId(),
                cr.getProposedEventDate(),
                targetStart,
                targetEnd,
                targetWholeDay,
                BLOCKING_STATUSES,
                booking.getId()
        );

        if (conflict.hasConflict()) {
            throw new BookingConflictException("Cannot approve: " + conflict.message() + " Original booking remains intact.");
        }

        String previousSlot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), Boolean.TRUE.equals(booking.getWholeDay()));

        booking.setVenue(targetVenue);
        booking.setEventDate(cr.getProposedEventDate());
        booking.setWholeDay(targetWholeDay);
        booking.setStartTime(targetStart);
        booking.setEndTime(targetEnd);
        booking.setAttendees(cr.getProposedAttendees());
        booking.setApprovedBy(adminUser);
        bookingRepository.save(booking);

        String newSlot = formatSlotSummary(targetVenue, cr.getProposedEventDate(), targetStart, targetEnd, cr.getProposedAttendees(), targetWholeDay);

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

        boolean targetWholeDay = req.getWholeDay() != null
                ? Boolean.TRUE.equals(req.getWholeDay())
                : Boolean.TRUE.equals(booking.getWholeDay());
        LocalTime targetStart = targetWholeDay ? LocalTime.MIDNIGHT : req.getStartTime();
        LocalTime targetEnd = targetWholeDay ? LocalTime.of(23, 59, 59) : req.getEndTime();

        validateSlotAndCapacity(targetVenue, req.getEventDate(), targetStart, targetEnd, req.getAttendees(), targetWholeDay);

        BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                targetVenue.getId(),
                req.getEventDate(),
                targetStart,
                targetEnd,
                targetWholeDay,
                BLOCKING_STATUSES,
                booking.getId()
        );

        if (conflict.hasConflict()) {
            throw new BookingConflictException("Cannot update event: " + conflict.message());
        }

        String previousSnapshot = formatSlotSummary(booking.getVenue(), booking.getEventDate(), booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), Boolean.TRUE.equals(booking.getWholeDay()))
                + " | Title: " + booking.getTitle();

        booking.setTitle(req.getTitle().trim());
        booking.setPurpose(trimOrNull(req.getPurpose()));
        booking.setVenue(targetVenue);
        booking.setEventDate(req.getEventDate());
        booking.setWholeDay(targetWholeDay);
        booking.setStartTime(targetStart);
        booking.setEndTime(targetEnd);
        booking.setAttendees(req.getAttendees());
        booking.setEquipmentRequirements(trimOrNull(req.getEquipmentRequirements()));
        booking.setSetupRequirements(trimOrNull(req.getSetupRequirements()));
        booking.setAdditionalRemarks(trimOrNull(req.getAdditionalRemarks()));

        Booking saved = bookingRepository.save(booking);

        String newSnapshot = formatSlotSummary(saved.getVenue(), saved.getEventDate(), saved.getStartTime(), saved.getEndTime(), saved.getAttendees(), Boolean.TRUE.equals(saved.getWholeDay()))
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
                BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                        r.getProposedVenue().getId(),
                        r.getProposedEventDate(),
                        r.getProposedStartTime(),
                        r.getProposedEndTime(),
                        Boolean.TRUE.equals(r.getProposedWholeDay()),
                        BLOCKING_STATUSES,
                        r.getBooking().getId()
                );
                dto.setProposedSlotAvailable(!conflict.hasConflict());
                dto.setAvailabilityMessage(conflict.hasConflict()
                        ? conflict.message()
                        : "Proposed slot is available (30-minute inter-event buffer respected)");
            }
        }
        return dto;
    }

    private void validateSlotAndCapacity(Venue venue, LocalDate date, LocalTime startTime, LocalTime endTime, Integer attendees, boolean wholeDay) {
        if (!Boolean.TRUE.equals(venue.getIsActive())) {
            throw new BadRequestException("The selected venue is currently inactive or under maintenance");
        }
        LocalDate today = LocalDate.now();
        if (date == null) {
            throw new BadRequestException("Event date is required");
        }
        if (wholeDay) {
            if (!date.isAfter(today)) {
                throw new BadRequestException("Whole Day bookings are permitted only for future dates");
            }
        } else {
            if (startTime == null || endTime == null || !startTime.isBefore(endTime)) {
                throw new BadRequestException("Start time must be strictly earlier than end time");
            }
            if (startTime.plusMinutes(15).isAfter(endTime)) {
                throw new BadRequestException("Event duration must be at least 15 minutes");
            }
            if (date.isBefore(today)) {
                throw new BadRequestException("Event date cannot be in the past");
            }
            if (date.isEqual(today) && startTime.isBefore(LocalTime.now())) {
                throw new BadRequestException("Event start time cannot be in the past today");
            }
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

    private static final DateTimeFormatter TIME_12H_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private String formatSlotSummary(Venue v, LocalDate d, LocalTime s, LocalTime e, Integer attendees, boolean wholeDay) {
        String venueName = v != null ? v.getName() : "N/A";
        String timeStr = wholeDay
                ? "Whole Day"
                : ((s != null ? s.format(TIME_12H_FMT) : "") + " - " + (e != null ? e.format(TIME_12H_FMT) : ""));
        return venueName + " on " + d + " (" + timeStr + "), " + attendees + " attendees";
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
