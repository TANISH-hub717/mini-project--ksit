package com.campus.booking;

import com.campus.booking.dto.AdminDirectBookingUpdateRequest;
import com.campus.booking.dto.AvailabilityCheckRequest;
import com.campus.booking.dto.AvailabilityResponse;
import com.campus.booking.dto.BookingApprovalRequest;
import com.campus.booking.dto.BookingRequest;
import com.campus.booking.dto.BookingResponse;
import com.campus.booking.dto.ChangeRequestReviewDto;
import com.campus.booking.dto.EventChangeRequestCreateDto;
import com.campus.booking.dto.EventChangeRequestResponse;
import com.campus.booking.entity.*;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.BookingConflictException;
import com.campus.booking.repository.*;
import com.campus.booking.service.BookingLifecycleService;
import com.campus.booking.service.BookingService;
import com.campus.booking.service.VenueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("null")
public class Phase1CWholeDayAndReferenceTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingLifecycleService lifecycleService;
    @Autowired private VenueService venueService;
    @Autowired private UserRepository userRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingReferenceCounterRepository counterRepository;
    @Autowired private EventChangeRequestRepository changeRequestRepository;
    @Autowired private EventHistoryRepository eventHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;

    private User faculty;
    private User admin;
    private DepartmentCell dept;
    private Venue audVenue;
    private Venue semVenue;
    private Venue conVenue;
    private Venue labVenue;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAllInBatch();
        eventHistoryRepository.deleteAllInBatch();
        changeRequestRepository.deleteAllInBatch();
        bookingRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentCellRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        BookingReferenceCounter counter = counterRepository.findById(1)
                .orElse(new BookingReferenceCounter(1, 1));
        counter.setNextSeq(1);
        counterRepository.saveAndFlush(counter);

        admin = userRepository.save(new User(
                "admin-1c@ksit.edu.in", "encoded", "Admin 1C", "ADM-1C",
                "Admin", "Admin", "9000000001", "ROLE_ADMIN"
        ));
        faculty = userRepository.save(new User(
                "faculty-1c@ksit.edu.in", "encoded", "Faculty 1C", "FAC-1C",
                "CSE", "Professor", "9000000002", "ROLE_FACULTY"
        ));
        dept = departmentCellRepository.save(new DepartmentCell(
                "CSE Dept", DepartmentType.DEPARTMENT, "CSE", admin
        ));

        audVenue = venueRepository.save(new Venue("Aud 1", VenueType.AUDITORIUM, "M", "1", "101", 300, "D", "E", "I"));
        semVenue = venueRepository.save(new Venue("Sem 1", VenueType.SEMINAR_HALL, "M", "2", "201", 120, "D", "E", "I"));
        conVenue = venueRepository.save(new Venue("Con 1", VenueType.CONFERENCE_HALL, "M", "3", "301", 60, "D", "E", "I"));
        labVenue = venueRepository.save(new Venue("Lab 1", VenueType.LABORATORY, "M", "4", "401", 50, "D", "E", "I"));
    }

    private BookingRequest buildReq(Venue v, LocalDate date, boolean wholeDay, LocalTime st, LocalTime et, String title) {
        BookingRequest req = new BookingRequest();
        req.setVenueId(v.getId());
        req.setDepartmentCellId(dept.getId());
        req.setTitle(title);
        req.setEventDate(date);
        req.setWholeDay(wholeDay);
        req.setStartTime(st);
        req.setEndTime(et);
        req.setAttendees(20);
        return req;
    }

    @Test
    @DisplayName("Whole Day booking blocks timed booking, and timed booking blocks Whole Day booking")
    void wholeDayVsTimedConflictsInBothDirections() {
        LocalDate d1 = LocalDate.now().plusDays(4);
        BookingResponse whole = bookingService.createBooking(buildReq(audVenue, d1, true, null, null, "Whole Day Conf"), faculty);
        assertTrue(Boolean.TRUE.equals(whole.getWholeDay()));
        assertEquals(LocalTime.of(0, 0), whole.getStartTime());
        assertEquals(LocalTime.of(23, 59, 59), whole.getEndTime());

        // Timed booking on same venue/date must fail with conflict
        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking(buildReq(audVenue, d1, false, LocalTime.of(10, 0), LocalTime.of(11, 0), "Timed"), faculty)
        );

        // Availability check for timed slot on same date must report unavailable
        AvailabilityCheckRequest avTimed = new AvailabilityCheckRequest(audVenue.getId(), d1, LocalTime.of(14, 0), LocalTime.of(15, 0));
        assertFalse(venueService.checkAvailability(avTimed).isAvailable());

        // Reverse direction: existing timed booking blocks Whole Day booking
        LocalDate d2 = LocalDate.now().plusDays(5);
        bookingService.createBooking(buildReq(semVenue, d2, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Morning Timed"), faculty);

        AvailabilityCheckRequest avWhole = new AvailabilityCheckRequest();
        avWhole.setVenueId(semVenue.getId());
        avWhole.setEventDate(d2);
        avWhole.setWholeDay(true);
        assertFalse(venueService.checkAvailability(avWhole).isAvailable());

        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking(buildReq(semVenue, d2, true, null, null, "Whole Day Blocked"), faculty)
        );
    }

    @Test
    @DisplayName("Whole Day booking is permitted only for future dates")
    void wholeDayRejectedForToday() {
        LocalDate today = LocalDate.now();
        AvailabilityCheckRequest av = new AvailabilityCheckRequest();
        av.setVenueId(audVenue.getId());
        av.setEventDate(today);
        av.setWholeDay(true);

        assertThrows(BadRequestException.class, () -> venueService.checkAvailability(av));
        assertThrows(BadRequestException.class, () ->
                bookingService.createBooking(buildReq(audVenue, today, true, null, null, "Today Whole"), faculty)
        );
    }

    @Test
    @DisplayName("Booking reference uses KSIT-DDMMYY-CODE-NNNN globally across all 4 venue types")
    void bookingReferenceFormatAndGlobalSequence() {
        LocalDate d1 = LocalDate.now().plusDays(3);
        LocalDate d2 = LocalDate.now().plusDays(4);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("ddMMyy");

        BookingResponse r1 = bookingService.createBooking(buildReq(audVenue, d1, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "E1"), faculty);
        BookingResponse r2 = bookingService.createBooking(buildReq(semVenue, d1, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "E2"), faculty);
        BookingResponse r3 = bookingService.createBooking(buildReq(conVenue, d2, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "E3"), faculty);
        BookingResponse r4 = bookingService.createBooking(buildReq(labVenue, d2, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "E4"), faculty);

        assertEquals("KSIT-" + d1.format(fmt) + "-AUD-0001", r1.getBookingReference());
        assertEquals("KSIT-" + d1.format(fmt) + "-SEM-0002", r2.getBookingReference());
        assertEquals("KSIT-" + d2.format(fmt) + "-CON-0003", r3.getBookingReference());
        assertEquals("KSIT-" + d2.format(fmt) + "-LAB-0004", r4.getBookingReference());
    }

    @Test
    @DisplayName("Sequence exhaustion above 9999 fails gracefully")
    void sequenceExhaustionHandledGracefully() {
        BookingReferenceCounter counter = counterRepository.findById(1).orElseThrow();
        counter.setNextSeq(10000);
        counterRepository.saveAndFlush(counter);

        LocalDate d = LocalDate.now().plusDays(3);
        assertThrows(BadRequestException.class, () ->
                bookingService.createBooking(buildReq(audVenue, d, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Overflow"), faculty)
        );
    }

    @Test
    @DisplayName("Legacy CRB booking references remain readable")
    void legacyCrbReferencesRemainReadable() {
        LocalDate d = LocalDate.now().plusDays(6);
        Booking legacy = new Booking(
                "CRB-2026-LEG01", audVenue, faculty, dept, "Legacy Event", "Desc",
                d, LocalTime.of(10, 0), LocalTime.of(12, 0), 40, null, null, null
        );
        legacy.setStatus(BookingStatus.APPROVED);
        bookingRepository.saveAndFlush(legacy);

        BookingResponse fetched = bookingService.getBookingById(legacy.getId(), faculty, false);
        assertEquals("CRB-2026-LEG01", fetched.getBookingReference());
        assertFalse(Boolean.TRUE.equals(fetched.getWholeDay()));

        List<BookingResponse> cal = bookingService.getCalendarBookings(d.minusDays(1), d.plusDays(1), null, null, null, null, faculty, false);
        assertTrue(cal.stream().anyMatch(b -> "CRB-2026-LEG01".equals(b.getBookingReference())));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Concurrent booking creation generates unique sequential KSIT references without duplicates")
    void concurrentReferenceGenerationIsUnique() throws Exception {
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        Venue[] venues = {audVenue, semVenue, conVenue, labVenue};
        LocalDate d = LocalDate.now().plusDays(10);

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                startGate.await(5, TimeUnit.SECONDS);
                BookingResponse res = bookingService.createBooking(
                        buildReq(venues[idx], d, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Concurrent " + idx),
                        faculty
                );
                return res.getBookingReference();
            }));
        }

        startGate.countDown();
        Set<String> refs = new HashSet<>();
        for (Future<String> f : futures) {
            refs.add(f.get(15, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertEquals(threads, refs.size(), "All concurrent booking references must be unique");
    }

    private BookingResponse createAndApprove(Venue v, LocalDate d, boolean wholeDay, LocalTime st, LocalTime et, String title) {
        BookingResponse created = bookingService.createBooking(buildReq(v, d, wholeDay, st, et, title), faculty);
        return bookingService.reviewBooking(created.getId(), new BookingApprovalRequest(BookingStatus.APPROVED, null), admin);
    }

    @Test
    @DisplayName("Faculty Whole Day -> Specific Time change request updates wholeDay=false and times on approval")
    void facultyWholeDayToSpecificTimeChangeRequestApproved() {
        LocalDate d = LocalDate.now().plusDays(12);
        BookingResponse approved = createAndApprove(audVenue, d, true, LocalTime.MIDNIGHT, LocalTime.of(23, 59, 59), "WD Event");
        assertTrue(Boolean.TRUE.equals(approved.getWholeDay()));

        EventChangeRequestCreateDto req = new EventChangeRequestCreateDto();
        req.setRequestType(ChangeRequestType.TIME_CHANGE);
        req.setProposedVenueId(audVenue.getId());
        req.setProposedEventDate(d);
        req.setProposedWholeDay(false);
        req.setProposedStartTime(LocalTime.of(10, 0));
        req.setProposedEndTime(LocalTime.of(12, 30));
        req.setProposedAttendees(50);
        req.setReason("Switching from whole day to morning session");

        EventChangeRequestResponse cr = lifecycleService.submitChangeRequest(approved.getId(), req, faculty);
        assertTrue(Boolean.TRUE.equals(cr.getCurrentWholeDay()));
        assertFalse(Boolean.TRUE.equals(cr.getProposedWholeDay()));

        ChangeRequestReviewDto review = new ChangeRequestReviewDto();
        review.setStatus(ChangeRequestStatus.APPROVED);
        review.setReviewRemarks("Approved");
        lifecycleService.reviewChangeRequest(cr.getId(), review, admin);

        Booking updated = bookingRepository.findById(approved.getId()).orElseThrow();
        assertFalse(Boolean.TRUE.equals(updated.getWholeDay()));
        assertEquals(LocalTime.of(10, 0), updated.getStartTime());
        assertEquals(LocalTime.of(12, 30), updated.getEndTime());
    }

    @Test
    @DisplayName("Faculty Specific Time -> Whole Day change request updates wholeDay=true and normalizes interval on approval")
    void facultySpecificTimeToWholeDayChangeRequestApproved() {
        LocalDate d = LocalDate.now().plusDays(13);
        BookingResponse approved = createAndApprove(semVenue, d, false, LocalTime.of(9, 0), LocalTime.of(11, 0), "Timed Event");
        assertFalse(Boolean.TRUE.equals(approved.getWholeDay()));

        EventChangeRequestCreateDto req = new EventChangeRequestCreateDto();
        req.setRequestType(ChangeRequestType.TIME_CHANGE);
        req.setProposedVenueId(semVenue.getId());
        req.setProposedEventDate(d);
        req.setProposedWholeDay(true);
        req.setProposedAttendees(40);
        req.setReason("Expanding event to whole day");

        EventChangeRequestResponse cr = lifecycleService.submitChangeRequest(approved.getId(), req, faculty);
        assertFalse(Boolean.TRUE.equals(cr.getCurrentWholeDay()));
        assertTrue(Boolean.TRUE.equals(cr.getProposedWholeDay()));

        ChangeRequestReviewDto review = new ChangeRequestReviewDto();
        review.setStatus(ChangeRequestStatus.APPROVED);
        review.setReviewRemarks("Approved");
        lifecycleService.reviewChangeRequest(cr.getId(), review, admin);

        Booking updated = bookingRepository.findById(approved.getId()).orElseThrow();
        assertTrue(Boolean.TRUE.equals(updated.getWholeDay()));
        assertEquals(LocalTime.MIDNIGHT, updated.getStartTime());
        assertEquals(LocalTime.of(23, 59, 59), updated.getEndTime());
    }

    @Test
    @DisplayName("Admin direct manage supports Whole Day <-> Specific Time transitions in both directions")
    void adminDirectManageTransitionsBothDirections() {
        LocalDate d = LocalDate.now().plusDays(14);
        BookingResponse approved = createAndApprove(conVenue, d, true, LocalTime.MIDNIGHT, LocalTime.of(23, 59, 59), "Admin Direct Event");

        AdminDirectBookingUpdateRequest toTimed = new AdminDirectBookingUpdateRequest();
        toTimed.setTitle("Admin Direct Event");
        toTimed.setVenueId(conVenue.getId());
        toTimed.setEventDate(d);
        toTimed.setWholeDay(false);
        toTimed.setStartTime(LocalTime.of(13, 0));
        toTimed.setEndTime(LocalTime.of(15, 0));
        toTimed.setAttendees(25);
        toTimed.setReason("Restrict to afternoon slot");

        BookingResponse timedRes = lifecycleService.adminDirectManage(approved.getId(), toTimed, admin);
        assertFalse(Boolean.TRUE.equals(timedRes.getWholeDay()));
        assertEquals(LocalTime.of(13, 0), timedRes.getStartTime());
        assertEquals(LocalTime.of(15, 0), timedRes.getEndTime());

        AdminDirectBookingUpdateRequest toWhole = new AdminDirectBookingUpdateRequest();
        toWhole.setTitle("Admin Direct Event");
        toWhole.setVenueId(conVenue.getId());
        toWhole.setEventDate(d);
        toWhole.setWholeDay(true);
        toWhole.setAttendees(25);
        toWhole.setReason("Restore full day reservation");

        BookingResponse wholeRes = lifecycleService.adminDirectManage(approved.getId(), toWhole, admin);
        assertTrue(Boolean.TRUE.equals(wholeRes.getWholeDay()));
        assertEquals(LocalTime.MIDNIGHT, wholeRes.getStartTime());
        assertEquals(LocalTime.of(23, 59, 59), wholeRes.getEndTime());
    }

    @Test
    @DisplayName("Availability conflicts block Whole Day <-> Specific Time transitions in both lifecycle paths")
    void changeRequestAndAdminDirectManageRejectOverlappingTransitions() {
        LocalDate d1 = LocalDate.now().plusDays(15);
        LocalDate d2 = LocalDate.now().plusDays(16);

        BookingResponse morning = createAndApprove(labVenue, d1, false, LocalTime.of(9, 0), LocalTime.of(11, 0), "Morning");
        createAndApprove(labVenue, d1, false, LocalTime.of(14, 0), LocalTime.of(16, 0), "Afternoon Blocker");

        EventChangeRequestCreateDto toWhole = new EventChangeRequestCreateDto();
        toWhole.setRequestType(ChangeRequestType.TIME_CHANGE);
        toWhole.setProposedVenueId(labVenue.getId());
        toWhole.setProposedEventDate(d1);
        toWhole.setProposedWholeDay(true);
        toWhole.setProposedAttendees(20);
        toWhole.setReason("Should conflict with afternoon booking");
        assertThrows(BookingConflictException.class, () -> lifecycleService.submitChangeRequest(morning.getId(), toWhole, faculty));

        BookingResponse wholeDayOnD2 = createAndApprove(labVenue, d2, true, LocalTime.MIDNIGHT, LocalTime.of(23, 59, 59), "All Day Blocker");
        assertTrue(Boolean.TRUE.equals(wholeDayOnD2.getWholeDay()));

        AdminDirectBookingUpdateRequest moveIntoWholeDay = new AdminDirectBookingUpdateRequest();
        moveIntoWholeDay.setTitle("Morning");
        moveIntoWholeDay.setVenueId(labVenue.getId());
        moveIntoWholeDay.setEventDate(d2);
        moveIntoWholeDay.setWholeDay(false);
        moveIntoWholeDay.setStartTime(LocalTime.of(10, 0));
        moveIntoWholeDay.setEndTime(LocalTime.of(12, 0));
        moveIntoWholeDay.setAttendees(20);
        moveIntoWholeDay.setReason("Should conflict with whole day booking");
        assertThrows(BookingConflictException.class, () -> lifecycleService.adminDirectManage(morning.getId(), moveIntoWholeDay, admin));
    }

    @Test
    @DisplayName("Rejected change request leaves original Whole Day booking completely unchanged")
    void rejectedChangeRequestPreservesOriginalWholeDayBooking() {
        LocalDate d = LocalDate.now().plusDays(17);
        BookingResponse approved = createAndApprove(audVenue, d, true, LocalTime.MIDNIGHT, LocalTime.of(23, 59, 59), "Keep Whole Day");

        EventChangeRequestCreateDto req = new EventChangeRequestCreateDto();
        req.setRequestType(ChangeRequestType.TIME_CHANGE);
        req.setProposedVenueId(audVenue.getId());
        req.setProposedEventDate(d);
        req.setProposedWholeDay(false);
        req.setProposedStartTime(LocalTime.of(10, 0));
        req.setProposedEndTime(LocalTime.of(11, 0));
        req.setProposedAttendees(30);
        req.setReason("Request partial day");

        EventChangeRequestResponse cr = lifecycleService.submitChangeRequest(approved.getId(), req, faculty);

        ChangeRequestReviewDto reject = new ChangeRequestReviewDto();
        reject.setStatus(ChangeRequestStatus.REJECTED);
        reject.setReviewRemarks("Full day reservation must remain intact");
        lifecycleService.reviewChangeRequest(cr.getId(), reject, admin);

        Booking intact = bookingRepository.findById(approved.getId()).orElseThrow();
        assertTrue(Boolean.TRUE.equals(intact.getWholeDay()));
        assertEquals(LocalTime.MIDNIGHT, intact.getStartTime());
        assertEquals(LocalTime.of(23, 59, 59), intact.getEndTime());
        assertEquals(BookingStatus.APPROVED, intact.getStatus());
    }

    @Test
    @DisplayName("Existing timed rescheduling preserves wholeDay=false")
    void existingTimedReschedulingPreservesWholeDayFalse() {
        LocalDate d1 = LocalDate.now().plusDays(18);
        LocalDate d2 = LocalDate.now().plusDays(19);
        BookingResponse approved = createAndApprove(semVenue, d1, false, LocalTime.of(9, 0), LocalTime.of(10, 30), "Timed Resched");

        EventChangeRequestCreateDto req = new EventChangeRequestCreateDto();
        req.setRequestType(ChangeRequestType.POSTPONEMENT);
        req.setProposedVenueId(semVenue.getId());
        req.setProposedEventDate(d2);
        req.setProposedWholeDay(false);
        req.setProposedStartTime(LocalTime.of(11, 0));
        req.setProposedEndTime(LocalTime.of(13, 0));
        req.setProposedAttendees(20);
        req.setReason("Reschedule timed session");

        EventChangeRequestResponse cr = lifecycleService.submitChangeRequest(approved.getId(), req, faculty);
        ChangeRequestReviewDto approve = new ChangeRequestReviewDto();
        approve.setStatus(ChangeRequestStatus.APPROVED);
        approve.setReviewRemarks("Approved");
        lifecycleService.reviewChangeRequest(cr.getId(), approve, admin);

        Booking updated = bookingRepository.findById(approved.getId()).orElseThrow();
        assertFalse(Boolean.TRUE.equals(updated.getWholeDay()));
        assertEquals(d2, updated.getEventDate());
        assertEquals(LocalTime.of(11, 0), updated.getStartTime());
        assertEquals(LocalTime.of(13, 0), updated.getEndTime());
    }
}
