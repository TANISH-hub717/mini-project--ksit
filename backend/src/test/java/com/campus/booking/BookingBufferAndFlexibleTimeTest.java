package com.campus.booking;

import com.campus.booking.dto.*;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("null")
public class BookingBufferAndFlexibleTimeTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingLifecycleService lifecycleService;
    @Autowired private VenueService venueService;
    @Autowired private UserRepository userRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private VenueMediaRepository venueMediaRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingReferenceCounterRepository counterRepository;
    @Autowired private EventChangeRequestRepository changeRequestRepository;
    @Autowired private EventHistoryRepository eventHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;

    private User admin;
    private User facultyA;
    private User facultyB;
    private DepartmentCell dept;
    private Venue venue1;
    private Venue venue2;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAllInBatch();
        eventHistoryRepository.deleteAllInBatch();
        changeRequestRepository.deleteAllInBatch();
        bookingRepository.deleteAllInBatch();
        venueMediaRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentCellRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        BookingReferenceCounter counter = counterRepository.findById(1)
                .orElse(new BookingReferenceCounter(1, 1));
        counter.setNextSeq(1);
        counterRepository.saveAndFlush(counter);

        admin = userRepository.save(new User(
                "admin-buf@ksit.edu.in", "encoded", "Buffer Admin", "ADM-BUF",
                "Admin", "Dean", "9100000001", "ROLE_ADMIN"
        ));
        facultyA = userRepository.save(new User(
                "fac-a-buf@ksit.edu.in", "encoded", "Faculty Alpha", "FAC-BUF1",
                "CSE", "Professor", "9100000002", "ROLE_FACULTY"
        ));
        facultyB = userRepository.save(new User(
                "fac-b-buf@ksit.edu.in", "encoded", "Faculty Beta", "FAC-BUF2",
                "ECE", "Professor", "9100000003", "ROLE_FACULTY"
        ));
        dept = departmentCellRepository.save(new DepartmentCell(
                "CSE Department", DepartmentType.DEPARTMENT, "CSE", admin
        ));

        venue1 = venueRepository.save(new Venue("Main Seminar Hall", VenueType.SEMINAR_HALL, "New Block", "1st", "101", 150, "Main", "Projector", null));
        venue2 = venueRepository.save(new Venue("Board Room", VenueType.CONFERENCE_HALL, "Old Block", "2nd", "202", 40, "Board", "Display", null));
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
    @DisplayName("Accepts flexible non-15-minute manual times such as 09:10, 10:20, 11:35, and 14:50")
    void acceptsFlexibleMinutesOutside15MinuteIntervals() {
        LocalDate d = LocalDate.now().plusDays(3);

        AvailabilityCheckRequest av1 = new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(9, 10), LocalTime.of(10, 20));
        assertTrue(venueService.checkAvailability(av1).isAvailable());

        BookingResponse b1 = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 10), LocalTime.of(10, 20), "Flexible Morning"), facultyA);
        assertEquals(LocalTime.of(9, 10), b1.getStartTime());
        assertEquals(LocalTime.of(10, 20), b1.getEndTime());

        // 10:20 + 30m = 10:50 -> 11:35 to 14:50 must succeed cleanly
        AvailabilityCheckRequest av2 = new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(11, 35), LocalTime.of(14, 50));
        assertTrue(venueService.checkAvailability(av2).isAvailable());

        BookingResponse b2 = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(11, 35), LocalTime.of(14, 50), "Flexible Afternoon"), facultyB);
        assertEquals(LocalTime.of(11, 35), b2.getStartTime());
        assertEquals(LocalTime.of(14, 50), b2.getEndTime());

        // Under 15-minute duration rejected
        assertThrows(BadRequestException.class, () ->
                bookingService.createBooking(buildReq(venue1, d.plusDays(1), false, LocalTime.of(9, 10), LocalTime.of(9, 20), "Too Short"), facultyA)
        );
    }

    @Test
    @DisplayName("Enforces 30-minute buffer after 09:00-10:00 (rejects 10:00, 10:15, 10:20, 10:29; allows 10:30) and reports earliest start")
    void enforcesForwardBufferExactlyAt30Minutes() {
        LocalDate d = LocalDate.now().plusDays(4);
        bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Existing Event"), facultyA);

        LocalTime[] rejectedStarts = {
                LocalTime.of(10, 0),
                LocalTime.of(10, 15),
                LocalTime.of(10, 20),
                LocalTime.of(10, 29)
        };
        for (LocalTime start : rejectedStarts) {
            LocalTime end = start.plusHours(1);
            AvailabilityResponse av = venueService.checkAvailability(new AvailabilityCheckRequest(venue1.getId(), d, start, end));
            assertFalse(av.isAvailable(), "Start " + start + " must be unavailable");
            assertTrue(av.isBufferConflict(), "Start " + start + " must flag bufferConflict");
            assertEquals(LocalTime.of(10, 30), av.getEarliestAvailableStartTime());
            assertTrue(av.getMessage().contains("10:30 AM"), "Message should indicate earliest start 10:30 AM: " + av.getMessage());

            BookingConflictException ex = assertThrows(BookingConflictException.class, () ->
                    bookingService.createBooking(buildReq(venue1, d, false, start, end, "Too Close " + start), facultyB)
            );
            assertTrue(ex.getMessage().contains("30-minute"));
        }

        // Exact 30-minute gap (10:30) succeeds
        AvailabilityResponse allowedAv = venueService.checkAvailability(new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(10, 30), LocalTime.of(11, 30)));
        assertTrue(allowedAv.isAvailable());
        BookingResponse created = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(10, 30), LocalTime.of(11, 30), "Exactly 10:30"), facultyB);
        assertEquals(LocalTime.of(10, 30), created.getStartTime());
    }

    @Test
    @DisplayName("Enforces 30-minute buffer in reverse order before an 11:00 booking and does not block different venues")
    void enforcesReverseBufferAndVenueIsolation() {
        LocalDate d = LocalDate.now().plusDays(5);
        bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(11, 0), LocalTime.of(12, 0), "Midday Session"), facultyA);

        // Ending at 10:31 or 10:45 violates 30-minute buffer before 11:00
        assertFalse(venueService.checkAvailability(new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(9, 30), LocalTime.of(10, 31))).isAvailable());
        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 30), LocalTime.of(10, 31), "Ends 10:31"), facultyB)
        );
        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 30), LocalTime.of(10, 45), "Ends 10:45"), facultyB)
        );

        // Different venue at overlapping/adjacent time is completely unaffected
        assertTrue(venueService.checkAvailability(new AvailabilityCheckRequest(venue2.getId(), d, LocalTime.of(10, 30), LocalTime.of(11, 30))).isAvailable());
        BookingResponse otherVenue = bookingService.createBooking(buildReq(venue2, d, false, LocalTime.of(10, 30), LocalTime.of(11, 30), "Other Venue"), facultyB);
        assertNotNull(otherVenue.getId());

        // Ending strictly at 10:30 before 11:00 on venue1 succeeds
        assertTrue(venueService.checkAvailability(new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(9, 30), LocalTime.of(10, 30))).isAvailable());
        BookingResponse exactEnd = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 30), LocalTime.of(10, 30), "Ends 10:30"), facultyB);
        assertEquals(LocalTime.of(10, 30), exactEnd.getEndTime());
    }

    @Test
    @DisplayName("Enforces 30-minute buffer across change requests, postponements, venue changes, and admin direct management while excluding self")
    void enforcesBufferInChangeRequestsAndAdminDirectManageAndExcludesSelf() {
        LocalDate d = LocalDate.now().plusDays(6);

        BookingResponse b1 = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Session 1"), facultyA);
        b1 = bookingService.reviewBooking(b1.getId(), new BookingApprovalRequest(BookingStatus.APPROVED, null), admin);
        final Long b1Id = b1.getId();

        BookingResponse b2 = bookingService.createBooking(buildReq(venue1, d, false, LocalTime.of(14, 0), LocalTime.of(15, 0), "Session 2"), facultyB);
        b2 = bookingService.reviewBooking(b2.getId(), new BookingApprovalRequest(BookingStatus.APPROVED, null), admin);
        final Long b2Id = b2.getId();

        // Self-modification exclusion: b1 checking 09:00-10:15 (no nearby later booking) succeeds excluding b1 itself
        AvailabilityCheckRequest selfCheck = new AvailabilityCheckRequest(venue1.getId(), d, LocalTime.of(9, 0), LocalTime.of(10, 15));
        selfCheck.setExcludeBookingId(b1Id);
        assertTrue(venueService.checkAvailability(selfCheck).isAvailable());

        // Time-change request for b2 into 10:15-11:15 fails buffer against b1 (09:00-10:00)
        EventChangeRequestCreateDto badTimeChange = new EventChangeRequestCreateDto();
        badTimeChange.setRequestType(ChangeRequestType.TIME_CHANGE);
        badTimeChange.setProposedVenueId(venue1.getId());
        badTimeChange.setProposedEventDate(d);
        badTimeChange.setProposedWholeDay(false);
        badTimeChange.setProposedStartTime(LocalTime.of(10, 15));
        badTimeChange.setProposedEndTime(LocalTime.of(11, 15));
        badTimeChange.setProposedAttendees(20);
        badTimeChange.setReason("Move closer");
        assertThrows(BookingConflictException.class, () -> lifecycleService.submitChangeRequest(b2Id, badTimeChange, facultyB));

        // Time-change request for b2 into 10:30-11:30 succeeds and can be approved
        EventChangeRequestCreateDto goodTimeChange = new EventChangeRequestCreateDto();
        goodTimeChange.setRequestType(ChangeRequestType.TIME_CHANGE);
        goodTimeChange.setProposedVenueId(venue1.getId());
        goodTimeChange.setProposedEventDate(d);
        goodTimeChange.setProposedWholeDay(false);
        goodTimeChange.setProposedStartTime(LocalTime.of(10, 30));
        goodTimeChange.setProposedEndTime(LocalTime.of(11, 30));
        goodTimeChange.setProposedAttendees(20);
        goodTimeChange.setReason("Valid 30m gap");
        EventChangeRequestResponse cr = lifecycleService.submitChangeRequest(b2Id, goodTimeChange, facultyB);
        assertTrue(Boolean.TRUE.equals(cr.getProposedSlotAvailable()));

        // Venue change onto venue2 succeeds, then check venue change onto venue1 respecting buffer
        BookingResponse b3OtherVenue = bookingService.createBooking(buildReq(venue2, d, false, LocalTime.of(10, 15), LocalTime.of(11, 15), "On Venue 2"), facultyB);
        b3OtherVenue = bookingService.reviewBooking(b3OtherVenue.getId(), new BookingApprovalRequest(BookingStatus.APPROVED, null), admin);

        final Long b3Id = b3OtherVenue.getId();
        EventChangeRequestCreateDto badVenueChange = new EventChangeRequestCreateDto();
        badVenueChange.setRequestType(ChangeRequestType.VENUE_CHANGE);
        badVenueChange.setProposedVenueId(venue1.getId());
        badVenueChange.setProposedEventDate(d);
        badVenueChange.setProposedWholeDay(false);
        badVenueChange.setProposedStartTime(LocalTime.of(10, 15));
        badVenueChange.setProposedEndTime(LocalTime.of(11, 15));
        badVenueChange.setProposedAttendees(20);
        badVenueChange.setReason("Move to Venue 1");
        assertThrows(BookingConflictException.class, () -> lifecycleService.submitChangeRequest(b3Id, badVenueChange, facultyB));

        // Admin direct manage also enforces buffer (rejects 10:20, allows self-update of b1 at 09:00-10:25)
        AdminDirectBookingUpdateRequest badAdminMove = new AdminDirectBookingUpdateRequest();
        badAdminMove.setTitle("Moved");
        badAdminMove.setVenueId(venue1.getId());
        badAdminMove.setEventDate(d);
        badAdminMove.setWholeDay(false);
        badAdminMove.setStartTime(LocalTime.of(10, 20));
        badAdminMove.setEndTime(LocalTime.of(11, 20));
        badAdminMove.setAttendees(20);
        badAdminMove.setReason("Direct update violating buffer");
        assertThrows(BookingConflictException.class, () -> lifecycleService.adminDirectManage(b3Id, badAdminMove, admin));

        AdminDirectBookingUpdateRequest selfExpand = new AdminDirectBookingUpdateRequest();
        selfExpand.setTitle("Session 1 Extended");
        selfExpand.setVenueId(venue1.getId());
        selfExpand.setEventDate(d);
        selfExpand.setWholeDay(false);
        selfExpand.setStartTime(LocalTime.of(9, 0));
        selfExpand.setEndTime(LocalTime.of(10, 25));
        selfExpand.setAttendees(20);
        selfExpand.setReason("Self update excludes self");
        BookingResponse updatedB1 = lifecycleService.adminDirectManage(b1Id, selfExpand, admin);
        assertEquals(LocalTime.of(10, 25), updatedB1.getEndTime());
    }

    @Test
    @DisplayName("Whole Day bookings retain full-day blocking and concurrent requests cannot bypass 30-minute buffer")
    void wholeDayBlockingAndConcurrentBufferEnforcement() throws Exception {
        LocalDate wholeDate = LocalDate.now().plusDays(7);
        bookingService.createBooking(buildReq(venue1, wholeDate, true, null, null, "Convocation"), facultyA);
        assertFalse(venueService.checkAvailability(new AvailabilityCheckRequest(venue1.getId(), wholeDate, LocalTime.of(10, 0), LocalTime.of(11, 0))).isAvailable());
        assertThrows(BookingConflictException.class, () ->
                bookingService.createBooking(buildReq(venue1, wholeDate, false, LocalTime.of(10, 0), LocalTime.of(11, 0), "Blocked by Whole Day"), facultyB)
        );

        // Concurrent booking race: two requests within 30 minutes of each other (10:30-11:30 and 11:45-12:45)
        LocalDate raceDate = LocalDate.now().plusDays(8);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        futures.add(pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                bookingService.createBooking(buildReq(venue1, raceDate, false, LocalTime.of(10, 30), LocalTime.of(11, 30), "Race A"), facultyA);
                return true;
            } catch (BookingConflictException e) {
                return false;
            }
        }));

        futures.add(pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                bookingService.createBooking(buildReq(venue1, raceDate, false, LocalTime.of(11, 45), LocalTime.of(12, 45), "Race B"), facultyB);
                return true;
            } catch (BookingConflictException e) {
                return false;
            }
        }));

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int succeeded = 0;
        for (Future<Boolean> f : futures) {
            if (Boolean.TRUE.equals(f.get(15, TimeUnit.SECONDS))) {
                succeeded++;
            }
        }
        pool.shutdownNow();

        assertEquals(1, succeeded, "Exactly one concurrent booking should succeed when intervals violate the 30-minute buffer");
    }
}
