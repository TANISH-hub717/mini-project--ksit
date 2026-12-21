package com.campus.booking.service;

import com.campus.booking.dto.AdminStatsResponse;
import com.campus.booking.dto.BookingApprovalRequest;
import com.campus.booking.dto.BookingRequest;
import com.campus.booking.dto.BookingResponse;
import com.campus.booking.entity.*;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.BookingConflictException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.EventChangeRequestRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final VenueRepository venueRepository;
    private final DepartmentCellRepository departmentCellRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final EventHistoryService eventHistoryService;
    private final NotificationService notificationService;
    private final EventChangeRequestRepository changeRequestRepository;
    private final BookingReferenceGenerator referenceGenerator;
    private final BookingConflictChecker conflictChecker;

    private static final DateTimeFormatter TIME_12H_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final List<BookingStatus> BLOCKING_STATUSES =
            Arrays.asList(BookingStatus.PENDING, BookingStatus.APPROVED);

    public BookingService(BookingRepository bookingRepository,
                          VenueRepository venueRepository,
                          DepartmentCellRepository departmentCellRepository,
                          UserRepository userRepository,
                          EmailService emailService,
                          EventHistoryService eventHistoryService,
                          NotificationService notificationService,
                          EventChangeRequestRepository changeRequestRepository,
                          BookingReferenceGenerator referenceGenerator,
                          BookingConflictChecker conflictChecker) {
        this.bookingRepository = bookingRepository;
        this.venueRepository = venueRepository;
        this.departmentCellRepository = departmentCellRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.eventHistoryService = eventHistoryService;
        this.notificationService = notificationService;
        this.changeRequestRepository = changeRequestRepository;
        this.referenceGenerator = referenceGenerator;
        this.conflictChecker = conflictChecker;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BookingResponse createBooking(BookingRequest req, User currentUser) {
        boolean isWholeDay = Boolean.TRUE.equals(req.getWholeDay());
        LocalDate today = LocalDate.now();
        LocalTime effectiveStart;
        LocalTime effectiveEnd;

        if (isWholeDay) {
            if (req.getEventDate() == null || !req.getEventDate().isAfter(today)) {
                throw new BadRequestException("Whole Day bookings are only permitted for future dates");
            }
            effectiveStart = LocalTime.of(0, 0);
            effectiveEnd = LocalTime.of(23, 59, 59);
        } else {
            if (req.getStartTime() == null || req.getEndTime() == null) {
                throw new BadRequestException("Start time and end time are required");
            }
            // 1. Time order validation
            if (!req.getStartTime().isBefore(req.getEndTime())) {
                throw new BadRequestException("Start time must be strictly earlier than end time");
            }

            // 2. Minimum duration validation (at least 15 minutes)
            if (req.getStartTime().plusMinutes(15).isAfter(req.getEndTime())) {
                throw new BadRequestException("Booking duration must be at least 15 minutes");
            }

            // 3. Date validation
            if (req.getEventDate().isBefore(today)) {
                throw new BadRequestException("Cannot create a booking request for a past date");
            }
            if (req.getEventDate().isEqual(today) && req.getStartTime().isBefore(LocalTime.now())) {
                throw new BadRequestException("Cannot schedule a booking for a past time slot today");
            }
            effectiveStart = req.getStartTime();
            effectiveEnd = req.getEndTime();
        }

        // 4. Venue existence & active status (with pessimistic write lock to serialize concurrent slot checks)
        Venue venue = venueRepository.findByIdWithLock(req.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with ID: " + req.getVenueId()));

        if (!Boolean.TRUE.equals(venue.getIsActive())) {
            throw new BadRequestException("The selected venue is currently inactive or under maintenance");
        }

        // 5. Capacity validation
        if (req.getAttendees() > venue.getCapacity()) {
            throw new BadRequestException("Expected attendees (" + req.getAttendees() +
                    ") exceeds venue capacity (" + venue.getCapacity() + " seats)");
        }

        // 6. Department / Cell existence
        DepartmentCell dept = departmentCellRepository.findById(req.getDepartmentCellId())
                .orElseThrow(() -> new ResourceNotFoundException("Department or Cell not found with ID: " + req.getDepartmentCellId()));

        if (!Boolean.TRUE.equals(dept.getIsActive())) {
            throw new BadRequestException("The selected department or institutional cell is inactive");
        }

        // 7. Atomic Concurrency, Overlap & 30-Minute Inter-Event Buffer Prevention
        BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                venue.getId(),
                req.getEventDate(),
                effectiveStart,
                effectiveEnd,
                isWholeDay,
                BLOCKING_STATUSES,
                null
        );

        if (conflict.hasConflict()) {
            throw new BookingConflictException(conflict.message());
        }

        // 8. Generate unique sequential booking reference: KSIT-DDMMYY-CODE-NNNN
        String bookingReference = referenceGenerator.nextReference(req.getEventDate(), venue.getType());

        Booking booking = new Booking(
                bookingReference,
                venue,
                currentUser,
                dept,
                req.getTitle().trim(),
                req.getPurpose() != null ? req.getPurpose().trim() : null,
                req.getEventDate(),
                effectiveStart,
                effectiveEnd,
                req.getAttendees(),
                req.getEquipmentRequirements() != null ? req.getEquipmentRequirements().trim() : null,
                req.getSetupRequirements() != null ? req.getSetupRequirements().trim() : null,
                req.getAdditionalRemarks() != null ? req.getAdditionalRemarks().trim() : null
        );
        booking.setWholeDay(isWholeDay);

        // Initial status is PENDING awaiting administrative review
        booking.setStatus(BookingStatus.PENDING);

        Booking saved = bookingRepository.save(booking);

        eventHistoryService.record(
                saved,
                "BOOKING_SUBMITTED",
                null,
                saved.getVenue().getName() + " on " + saved.getEventDate() + (isWholeDay
                        ? " (Whole Day)"
                        : " (" + saved.getStartTime().format(TIME_12H_FMT) + " - " + saved.getEndTime().format(TIME_12H_FMT) + ")"),
                currentUser,
                "Booking request submitted"
        );
        notificationService.notifyAdmins(
                saved,
                "New Booking Request: " + saved.getTitle(),
                currentUser.getFullName() + " submitted a booking request (" + saved.getBookingReference() + ") for " + saved.getVenue().getName() + ".",
                "BOOKING_SUBMITTED"
        );

        // Notify receptionist asynchronously/safely via EmailService
        emailService.sendNewBookingNotificationToReceptionist(saved);

        return enrichResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getMyBookings(User currentUser) {
        return bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(currentUser.getId())
                .stream()
                .map(this::enrichResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getCalendarBookings(LocalDate fromDate, LocalDate toDate,
                                                    Long venueId, VenueType venueType,
                                                    Long departmentCellId, BookingStatus status) {
        return getCalendarBookings(fromDate, toDate, venueId, venueType, departmentCellId, status, null, false);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getCalendarBookings(LocalDate fromDate, LocalDate toDate,
                                                    Long venueId, VenueType venueType,
                                                    Long departmentCellId, BookingStatus status,
                                                    User currentUser, boolean isAdmin) {
        LocalDate start = fromDate != null ? fromDate : LocalDate.now().minusMonths(1);
        LocalDate end = toDate != null ? toDate : LocalDate.now().plusMonths(2);

        List<Booking> list = bookingRepository.findByEventDateBetweenOrderByEventDateAscStartTimeAsc(start, end);

        return list.stream()
                .filter(b -> venueId == null || (b.getVenue() != null && b.getVenue().getId().equals(venueId)))
                .filter(b -> venueType == null || (b.getVenue() != null && b.getVenue().getType() == venueType))
                .filter(b -> departmentCellId == null || (b.getDepartmentCell() != null && b.getDepartmentCell().getId().equals(departmentCellId)))
                .filter(b -> status == null || b.getStatus() == status)
                .map(b -> toCalendarBookingResponse(b, currentUser, isAdmin))
                .collect(Collectors.toList());
    }

    private BookingResponse toCalendarBookingResponse(Booking b, User currentUser, boolean isAdmin) {
        BookingResponse res = BookingResponse.fromEntity(b);
        boolean isOwner = currentUser != null && b.getUser() != null && b.getUser().getId().equals(currentUser.getId());

        if (currentUser == null) {
            // Public unauthenticated visitor: redact organiser PII and internal review metadata
            res.setUserId(null);
            res.setUserEmail(null);
            res.setUserStaffId(null);
            res.setUserPhone(null);
            res.setRejectionReason(null);
            res.setApprovedByName(null);
            res.setAdditionalRemarks(null);
        } else if (!isAdmin && !isOwner) {
            // Authenticated non-owner faculty: redact other faculty member's contact/staff PII
            res.setUserEmail(null);
            res.setUserStaffId(null);
            res.setUserPhone(null);
            res.setRejectionReason(null);
        }
        return res;
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getAllBookingsAdmin() {
        return bookingRepository.findAllByOrderByEventDateDescStartTimeDesc()
                .stream()
                .map(this::enrichResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long id, User currentUser, boolean isAdmin) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + id));

        if (!isAdmin && !booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view this booking");
        }

        return enrichResponse(booking);
    }

    @Transactional
    public BookingResponse cancelBooking(Long id, User currentUser, boolean isAdmin) {
        return cancelBooking(id, currentUser, isAdmin, null);
    }

    @Transactional
    public BookingResponse cancelBooking(Long id, User currentUser, boolean isAdmin, String reason) {
        Booking booking = bookingRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + id));

        if (!isAdmin && !booking.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You can only cancel your own bookings");
        }

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BadRequestException("Booking is already cancelled");
        }
        if (booking.getStatus() == BookingStatus.REJECTED) {
            throw new BadRequestException("Cannot cancel a rejected booking request");
        }
        if (!isAdmin && booking.getStatus() == BookingStatus.APPROVED) {
            throw new BadRequestException("Approved events must be cancelled through a cancellation request");
        }

        String previousStatus = booking.getStatus().name();
        booking.setStatus(BookingStatus.CANCELLED);
        Booking updated = bookingRepository.save(booking);

        String cancelReason = (reason != null && !reason.trim().isBlank())
                ? reason.trim()
                : (isAdmin ? "Cancelled by administrator" : "Cancelled by organiser");

        List<EventChangeRequest> pendingRequests = changeRequestRepository.findByBookingIdAndStatus(booking.getId(), ChangeRequestStatus.PENDING);
        for (EventChangeRequest cr : pendingRequests) {
            cr.setStatus(ChangeRequestStatus.CANCELLED);
            cr.setReviewedBy(currentUser);
            cr.setReviewRemarks("Automatically closed because the event was cancelled");
            cr.setReviewedAt(java.time.LocalDateTime.now());
            changeRequestRepository.save(cr);
        }

        eventHistoryService.record(
                updated,
                "EVENT_CANCELLED",
                "Status: " + previousStatus,
                "Status: CANCELLED",
                currentUser,
                cancelReason
        );

        if (isAdmin && !booking.getUser().getId().equals(currentUser.getId())) {
            notificationService.notifyUser(
                    booking.getUser(),
                    updated,
                    "Event Cancelled by Administrator",
                    "Your event \"" + updated.getTitle() + "\" (" + updated.getBookingReference() + ") was cancelled by an administrator. Reason: " + cancelReason,
                    "EVENT_CANCELLED"
            );
        } else if (!isAdmin) {
            String venueName = updated.getEffectiveVenueName() != null ? updated.getEffectiveVenueName() : "Campus Venue";
            notificationService.notifyAdmins(
                    updated,
                    "Booking Cancelled by Faculty: " + updated.getTitle(),
                    currentUser.getFullName() + " cancelled their pending booking (" + updated.getBookingReference()
                            + ") for " + venueName + ". Reason: " + cancelReason,
                    "BOOKING_CANCELLED_BY_FACULTY"
            );
        }

        return enrichResponse(updated);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BookingResponse reviewBooking(Long id, BookingApprovalRequest req, User adminUser) {
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + id));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BadRequestException("Cannot approve or reject a cancelled booking");
        }

        if (req.getStatus() == BookingStatus.APPROVED) {
            if (booking.getVenue() == null) {
                throw new BadRequestException("Cannot approve booking because its venue has been deleted");
            }
            venueRepository.findByIdWithLock(booking.getVenue().getId());
            // Re-verify availability including 30-minute inter-event buffer against APPROVED reservations
            BookingConflictChecker.ConflictEvaluation conflict = conflictChecker.evaluate(
                    booking.getVenue().getId(),
                    booking.getEventDate(),
                    booking.getStartTime(),
                    booking.getEndTime(),
                    Boolean.TRUE.equals(booking.getWholeDay()),
                    List.of(BookingStatus.APPROVED),
                    booking.getId()
            );

            if (conflict.hasConflict()) {
                throw new BookingConflictException("Cannot approve: " + conflict.message());
            }

            booking.setStatus(BookingStatus.APPROVED);
            booking.setApprovedBy(adminUser);
            booking.setRejectionReason(null);
        } else if (req.getStatus() == BookingStatus.REJECTED) {
            booking.setStatus(BookingStatus.REJECTED);
            booking.setApprovedBy(adminUser);
            booking.setRejectionReason(req.getRejectionReason() != null ? req.getRejectionReason().trim() : "Rejected by Administrator");
        } else {
            throw new BadRequestException("Invalid review decision: must be APPROVED or REJECTED");
        }

        Booking updated = bookingRepository.save(booking);

        String action = req.getStatus() == BookingStatus.APPROVED ? "BOOKING_APPROVED" : "BOOKING_REJECTED";
        eventHistoryService.record(
                updated,
                action,
                "Status: PENDING",
                "Status: " + req.getStatus().name(),
                adminUser,
                req.getStatus() == BookingStatus.REJECTED ? updated.getRejectionReason() : "Approved by administrator"
        );
        notificationService.notifyUser(
                updated.getUser(),
                updated,
                req.getStatus() == BookingStatus.APPROVED ? "Booking Approved: " + updated.getTitle() : "Booking Rejected: " + updated.getTitle(),
                req.getStatus() == BookingStatus.APPROVED
                        ? "Your booking \"" + updated.getTitle() + "\" (" + updated.getBookingReference() + ") has been approved."
                        : "Your booking \"" + updated.getTitle() + "\" (" + updated.getBookingReference() + ") was rejected. Reason: " + updated.getRejectionReason(),
                action
        );

        return enrichResponse(updated);
    }

    private BookingResponse enrichResponse(Booking b) {
        BookingResponse res = BookingResponse.fromEntity(b);
        List<EventChangeRequest> pending = changeRequestRepository.findByBookingIdAndStatus(b.getId(), ChangeRequestStatus.PENDING);
        res.setHasPendingChangeRequest(!pending.isEmpty());
        if (!pending.isEmpty()) {
            res.setPendingRequestType(pending.get(0).getRequestType().name());
        }
        return res;
    }

    @Transactional(readOnly = true)
    public AdminStatsResponse getAdminStats() {
        long totalVenues = venueRepository.count();
        long activeVenues = venueRepository.countByIsActiveTrue();
        long totalBookings = bookingRepository.count();
        long pending = bookingRepository.countByStatus(BookingStatus.PENDING);
        long approved = bookingRepository.countByStatus(BookingStatus.APPROVED);
        long rejected = bookingRepository.countByStatus(BookingStatus.REJECTED);
        long cancelled = bookingRepository.countByStatus(BookingStatus.CANCELLED);
        long upcoming = bookingRepository.countByEventDateGreaterThanEqualAndStatus(LocalDate.now(), BookingStatus.APPROVED);
        long totalFaculty = userRepository.countByRole("ROLE_FACULTY");

        return new AdminStatsResponse(
                totalVenues,
                activeVenues,
                totalBookings,
                pending,
                approved,
                rejected,
                cancelled,
                upcoming,
                totalFaculty
        );
    }

    @Transactional(readOnly = true)
    public List<com.campus.booking.dto.FacultyResponse> getFacultyList(String query) {
        List<User> list = (query != null && !query.trim().isBlank())
                ? userRepository.searchFaculty(query.trim())
                : userRepository.findByRoleOrderByCreatedAtDesc("ROLE_FACULTY");

        return list.stream()
                .filter(u -> u.getEmail() == null || !u.getEmail().endsWith("@campus.deleted"))
                .map(u -> {
                    long totalBookings = bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(u.getId()).size();
                    return com.campus.booking.dto.FacultyResponse.fromEntity(u, totalBookings);
                }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public com.campus.booking.dto.FacultyResponse getFacultyById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty member not found with ID: " + id));
        long totalBookings = bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(user.getId()).size();
        return com.campus.booking.dto.FacultyResponse.fromEntity(user, totalBookings);
    }
}
