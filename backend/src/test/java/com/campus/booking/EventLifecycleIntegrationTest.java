package com.campus.booking;

import com.campus.booking.dto.ChangeRequestReviewDto;
import com.campus.booking.entity.*;
import com.campus.booking.repository.*;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.BookingLifecycleService;
import com.campus.booking.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@SuppressWarnings("null")
public class EventLifecycleIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private EventChangeRequestRepository changeRequestRepository;
    @Autowired private EventHistoryRepository eventHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private BookingLifecycleService bookingLifecycleService;
    @MockitoSpyBean private NotificationService notificationService;

    private User faculty1;
    private User faculty2;
    private User admin;
    private Venue venueA;
    private Venue venueB;
    private DepartmentCell dept;

    private String faculty1Token;
    private String faculty2Token;
    private String adminToken;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAllInBatch();
        eventHistoryRepository.deleteAllInBatch();
        changeRequestRepository.deleteAllInBatch();
        bookingRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentCellRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        admin = userRepository.save(new User(
                "admin-lifecycle@ksit.edu.in", passwordEncoder.encode("Admin@123"),
                "Admin User", "ADM-901", "Administration", "Administrator", "+91 9000000001", "ROLE_ADMIN"
        ));
        faculty1 = userRepository.save(new User(
                "faculty1-lifecycle@ksit.edu.in", passwordEncoder.encode("Faculty@123"),
                "Dr. Priya Nair", "FAC-901", "CSE", "Professor", "+91 9000000002", "ROLE_FACULTY"
        ));
        faculty2 = userRepository.save(new User(
                "faculty2-lifecycle@ksit.edu.in", passwordEncoder.encode("Faculty@123"),
                "Prof. Karthik Rao", "FAC-902", "ECE", "Assistant Professor", "+91 9000000003", "ROLE_FACULTY"
        ));

        dept = departmentCellRepository.save(new DepartmentCell(
                "Computer Science & Engineering", DepartmentType.DEPARTMENT, "CSE Dept", admin
        ));

        venueA = venueRepository.save(new Venue(
                "KSIT Main Auditorium", VenueType.AUDITORIUM, "Main Block", "Ground Floor", "AUD-01",
                300, "Main auditorium", "Projector, PA System", "Book 48h prior"
        ));
        venueB = venueRepository.save(new Venue(
                "KSIT Seminar Hall 1", VenueType.SEMINAR_HALL, "Academic Block", "2nd Floor", "SH-201",
                120, "Seminar hall", "Smart Board", "Standard rules"
        ));

        faculty1Token = jwtService.generateToken(new UserPrincipal(faculty1));
        faculty2Token = jwtService.generateToken(new UserPrincipal(faculty2));
        adminToken = jwtService.generateToken(new UserPrincipal(admin));
    }

    private Booking createApprovedBooking(User owner, Venue venue, LocalDate date, LocalTime start, LocalTime end, String title) {
        Booking b = new Booking(
                "CRB-2026-" + System.nanoTime() % 100000,
                venue, owner, dept, title, "Academic Symposium",
                date, start, end, 80, "Mic, Projector", "Podium", "None"
        );
        b.setStatus(BookingStatus.APPROVED);
        b.setApprovedBy(admin);
        return bookingRepository.save(b);
    }

    @Test
    @DisplayName("Faculty edits non-resource event details and records immutable history")
    void facultyEditsNonResourceDetails() throws Exception {
        Booking booking = createApprovedBooking(
                faculty1, venueA, LocalDate.now().plusDays(5), LocalTime.of(10, 0), LocalTime.of(12, 0), "AI Workshop"
        );

        String payload = """
                {
                  "title": "AI & GenAI Workshop",
                  "purpose": "Updated curriculum workshop for 6th sem",
                  "equipmentRequirements": "2 Wireless Mics, Projector",
                  "setupRequirements": "Theatre seating",
                  "additionalRemarks": "Guest speaker arriving at 9:30 AM"
                }
                """;

        mockMvc.perform(put("/api/bookings/" + booking.getId() + "/details")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("AI & GenAI Workshop"));

        List<EventHistory> history = eventHistoryRepository.findByBookingIdOrderByCreatedAtDescIdDesc(booking.getId());
        assertFalse(history.isEmpty());
        assertEquals("DETAILS_EDITED", history.get(0).getActionType());
        assertEquals(faculty1.getFullName(), history.get(0).getActorName());
    }

    @Test
    @DisplayName("Full postponement lifecycle: faculty requests, admin compares & approves, original slot released, notifications created")
    void fullPostponementWorkflow() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(6);
        LocalDate newDate = LocalDate.now().plusDays(10);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(10, 0), LocalTime.of(12, 0), "Annual Tech Talk"
        );

        String reqPayload = String.format("""
                {
                  "requestType": "POSTPONEMENT",
                  "proposedVenueId": %d,
                  "proposedEventDate": "%s",
                  "proposedStartTime": "14:00:00",
                  "proposedEndTime": "16:00:00",
                  "proposedAttendees": 90,
                  "reason": "Keynote speaker rescheduled travel"
                }
                """, venueA.getId(), newDate);

        MvcResult submitRes = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();

        Long requestId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Original booking must remain unchanged while pending
        Booking untouched = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(origDate, untouched.getEventDate());
        assertEquals(BookingStatus.APPROVED, untouched.getStatus());

        // Admin should have received notification
        assertTrue(notificationRepository.countByRecipientIdAndIsReadFalse(admin.getId()) >= 1);

        // Admin lists pending requests and sees availability
        mockMvc.perform(get("/api/admin/change-requests?status=PENDING")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(requestId))
                .andExpect(jsonPath("$.data[0].proposedSlotAvailable").value(true));

        // Admin approves postponement
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewRemarks\":\"Approved by Principal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // Booking updated to new date & time
        Booking updated = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(newDate, updated.getEventDate());
        assertEquals(LocalTime.of(14, 0), updated.getStartTime());

        // Old slot is now free for another booking
        long oldSlotOverlaps = bookingRepository.countOverlappingBookings(
                venueA.getId(), origDate, LocalTime.of(10, 0), LocalTime.of(12, 0),
                List.of(BookingStatus.PENDING, BookingStatus.APPROVED)
        );
        assertEquals(0, oldSlotOverlaps);

        // Faculty received approval notification & can mark it as read
        MvcResult notifRes = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + faculty1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount", greaterThanOrEqualTo(1)))
                .andReturn();

        JsonNode firstNotif = objectMapper.readTree(notifRes.getResponse().getContentAsString())
                .path("data").path("notifications").get(0);
        long notifId = firstNotif.path("id").asLong();

        // Another user cannot mark faculty1's notification as read
        mockMvc.perform(put("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + faculty2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + faculty1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        // Admin global audit logs include postponement request and approval
        mockMvc.perform(get("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].actionType", hasItems("POSTPONEMENT_REQUESTED", "EVENT_RESCHEDULED")));
    }

    @Test
    @DisplayName("Conflict at approval time rejects safely and preserves original confirmed booking")
    void conflictAtApprovalPreservesOriginalBooking() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(4);
        LocalDate targetDate = LocalDate.now().plusDays(8);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(9, 0), LocalTime.of(11, 0), "Robotics Expo"
        );

        String reqPayload = String.format("""
                {
                  "requestType": "VENUE_CHANGE",
                  "proposedVenueId": %d,
                  "proposedEventDate": "%s",
                  "proposedStartTime": "10:00:00",
                  "proposedEndTime": "12:00:00",
                  "proposedAttendees": 80,
                  "reason": "Need smaller hall"
                }
                """, venueB.getId(), targetDate);

        MvcResult submitRes = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqPayload))
                .andExpect(status().isCreated())
                .andReturn();

        Long requestId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Meanwhile another approved booking takes target slot in venueB
        createApprovedBooking(faculty2, venueB, targetDate, LocalTime.of(10, 0), LocalTime.of(12, 0), "ECE Seminar");

        // Admin approval must fail with 409 Conflict
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isConflict());

        // Original booking remains completely intact
        Booking intact = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(venueA.getId(), intact.getVenue().getId());
        assertEquals(origDate, intact.getEventDate());
        assertEquals(BookingStatus.APPROVED, intact.getStatus());
    }

    @Test
    @DisplayName("Security: faculty cannot modify others' events, cannot approve own request, and cannot duplicate pending requests")
    void securityAndDuplicateGuards() throws Exception {
        LocalDate date = LocalDate.now().plusDays(7);
        Booking booking = createApprovedBooking(
                faculty1, venueA, date, LocalTime.of(10, 0), LocalTime.of(12, 0), "Hackathon"
        );

        // Faculty2 cannot edit faculty1's event
        mockMvc.perform(put("/api/bookings/" + booking.getId() + "/details")
                        .header("Authorization", "Bearer " + faculty2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());

        // Faculty1 submits cancellation request
        MvcResult cancelReq = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestType\":\"CANCELLATION\",\"reason\":\"Event postponed indefinitely\"}"))
                .andExpect(status().isCreated())
                .andReturn();

        Long requestId = objectMapper.readTree(cancelReq.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Duplicate pending cancellation request is rejected
        mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestType\":\"CANCELLATION\",\"reason\":\"Duplicate\"}"))
                .andExpect(status().isBadRequest());

        // Faculty1 cannot approve their own change request
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());

        // Admin rejection requires reason
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\",\"reviewRemarks\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Admin rejects with reason -> original booking preserved
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\",\"reviewRemarks\":\"Please reschedule instead of cancelling\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        Booking stillApproved = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(BookingStatus.APPROVED, stillApproved.getStatus());

        // Second review attempt on already-processed request is rejected
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Admin direct management & cancellation auto-close pending requests and notify faculty")
    void adminDirectManageAndCancel() throws Exception {
        LocalDate date = LocalDate.now().plusDays(5);
        Booking booking = createApprovedBooking(
                faculty1, venueA, date, LocalTime.of(11, 0), LocalTime.of(13, 0), "Placement Drive"
        );

        // Faculty submits a pending postponement
        LocalDate newDate = LocalDate.now().plusDays(9);
        mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "requestType": "POSTPONEMENT",
                                  "proposedVenueId": %d,
                                  "proposedEventDate": "%s",
                                  "proposedStartTime": "11:00:00",
                                  "proposedEndTime": "13:00:00",
                                  "proposedAttendees": 80,
                                  "reason": "Company requested later date"
                                }
                                """, venueA.getId(), newDate)))
                .andExpect(status().isCreated());

        // Admin directly edits venue & time
        String directEdit = String.format("""
                {
                  "title": "Placement Drive - Phase 1",
                  "purpose": "Campus Recruitment",
                  "venueId": %d,
                  "eventDate": "%s",
                  "startTime": "14:00:00",
                  "endTime": "16:00:00",
                  "attendees": 100,
                  "reason": "Main auditorium reserved for convocation"
                }
                """, venueB.getId(), date.plusDays(1));

        mockMvc.perform(put("/api/admin/bookings/" + booking.getId() + "/direct-manage")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directEdit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.venueName").value("KSIT Seminar Hall 1"));

        // Admin cancels event -> pending change request must be auto-closed
        mockMvc.perform(put("/api/admin/bookings/" + booking.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Company cancelled drive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        assertTrue(changeRequestRepository.findByBookingIdAndStatus(booking.getId(), ChangeRequestStatus.PENDING).isEmpty());
        assertTrue(notificationRepository.countByRecipientIdAndIsReadFalse(faculty1.getId()) >= 2);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Concurrency: two admins concurrently approving the same EventChangeRequest results in exactly one approval")
    void concurrentApprovalOfSameChangeRequestOnlySucceedsOnce() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(5);
        LocalDate newDate = LocalDate.now().plusDays(9);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(10, 0), LocalTime.of(12, 0), "Concurrent Symposium"
        );

        String reqPayload = String.format("""
                {
                  "requestType": "POSTPONEMENT",
                  "proposedVenueId": %d,
                  "proposedEventDate": "%s",
                  "proposedStartTime": "14:00:00",
                  "proposedEndTime": "16:00:00",
                  "proposedAttendees": 95,
                  "reason": "Schedule conflict with keynote"
                }
                """, venueA.getId(), newDate);

        MvcResult submitRes = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqPayload))
                .andExpect(status().isCreated())
                .andReturn();

        Long requestId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    int status = mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                                    .header("Authorization", "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"status\":\"APPROVED\",\"reviewRemarks\":\"Concurrent approval\"}"))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                    statuses.add(status);
                    return null;
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(2, statuses.size());
        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "Expected exactly one 200 OK, got: " + statuses);
        assertEquals(1, statuses.stream().filter(s -> s == 400).count(), "Expected exactly one 400 Bad Request, got: " + statuses);

        Booking updated = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(newDate, updated.getEventDate());
        assertEquals(LocalTime.of(14, 0), updated.getStartTime());
        assertEquals(95, updated.getAttendees());

        EventChangeRequest cr = changeRequestRepository.findById(requestId).orElseThrow();
        assertEquals(ChangeRequestStatus.APPROVED, cr.getStatus());

        long rescheduledHistoryCount = eventHistoryRepository.findByBookingIdOrderByCreatedAtDescIdDesc(booking.getId())
                .stream()
                .filter(h -> "EVENT_RESCHEDULED".equals(h.getActionType()))
                .count();
        assertEquals(1, rescheduledHistoryCount);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Rollback: runtime exception in NotificationService rolls back booking reschedule and change request status")
    void reschedulingRollsBackCleanlyWhenNotificationFails() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(4);
        LocalDate newDate = LocalDate.now().plusDays(11);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(9, 0), LocalTime.of(11, 0), "Rollback Test Event"
        );

        String reqPayload = String.format("""
                {
                  "requestType": "POSTPONEMENT",
                  "proposedVenueId": %d,
                  "proposedEventDate": "%s",
                  "proposedStartTime": "15:00:00",
                  "proposedEndTime": "17:00:00",
                  "proposedAttendees": 100,
                  "reason": "Testing atomic rollback"
                }
                """, venueB.getId(), newDate);

        MvcResult submitRes = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqPayload))
                .andExpect(status().isCreated())
                .andReturn();

        Long requestId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        Mockito.doThrow(new RuntimeException("Simulated notification failure"))
                .when(notificationService)
                .notifyUser(Mockito.any(), Mockito.any(), Mockito.anyString(), Mockito.anyString(), Mockito.anyString());

        try {
            ChangeRequestReviewDto reviewDto = new ChangeRequestReviewDto();
            reviewDto.setStatus(ChangeRequestStatus.APPROVED);
            reviewDto.setReviewRemarks("Should roll back");

            RuntimeException ex = assertThrows(RuntimeException.class,
                    () -> bookingLifecycleService.reviewChangeRequest(requestId, reviewDto, admin));
            assertEquals("Simulated notification failure", ex.getMessage());
        } finally {
            Mockito.reset(notificationService);
        }

        // Verify booking and change request were completely rolled back
        Booking intact = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(venueA.getId(), intact.getVenue().getId());
        assertEquals(origDate, intact.getEventDate());
        assertEquals(LocalTime.of(9, 0), intact.getStartTime());
        assertEquals(80, intact.getAttendees());

        EventChangeRequest cr = changeRequestRepository.findById(requestId).orElseThrow();
        assertEquals(ChangeRequestStatus.PENDING, cr.getStatus());

        long rescheduledHistoryCount = eventHistoryRepository.findByBookingIdOrderByCreatedAtDescIdDesc(booking.getId())
                .stream()
                .filter(h -> "EVENT_RESCHEDULED".equals(h.getActionType()))
                .count();
        assertEquals(0, rescheduledHistoryCount);
    }

    @Test
    @DisplayName("Deactivated venue before approval rejects change request and preserves original booking")
    void deactivatedVenueBeforeApprovalRejectsAndPreservesBooking() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(5);
        LocalDate targetDate = LocalDate.now().plusDays(8);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(10, 0), LocalTime.of(12, 0), "Deactivated Venue Guard"
        );

        String reqPayload = String.format("""
                {
                  "requestType": "VENUE_CHANGE",
                  "proposedVenueId": %d,
                  "proposedEventDate": "%s",
                  "proposedStartTime": "10:00:00",
                  "proposedEndTime": "12:00:00",
                  "proposedAttendees": 80,
                  "reason": "Prefer seminar hall"
                }
                """, venueB.getId(), targetDate);

        MvcResult submitRes = mockMvc.perform(post("/api/bookings/" + booking.getId() + "/change-requests")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqPayload))
                .andExpect(status().isCreated())
                .andReturn();

        Long requestId = objectMapper.readTree(submitRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Deactivate target venue before admin reviews
        venueB.setIsActive(false);
        venueRepository.save(venueB);

        // Admin queue should report proposedSlotAvailable = false
        mockMvc.perform(get("/api/admin/change-requests?status=PENDING")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(requestId))
                .andExpect(jsonPath("$.data[0].proposedSlotAvailable").value(false))
                .andExpect(jsonPath("$.data[0].availabilityMessage").value("Proposed venue is currently inactive"));

        // Admin approval must fail with 400 Bad Request
        mockMvc.perform(put("/api/admin/change-requests/" + requestId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isBadRequest());

        Booking intact = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(venueA.getId(), intact.getVenue().getId());
        assertEquals(origDate, intact.getEventDate());
    }

    @Test
    @DisplayName("Admin direct manage rejects past dates and preserves original booking")
    void adminDirectManageRejectsPastDate() throws Exception {
        LocalDate origDate = LocalDate.now().plusDays(6);
        Booking booking = createApprovedBooking(
                faculty1, venueA, origDate, LocalTime.of(10, 0), LocalTime.of(12, 0), "Past Date Guard"
        );

        String directEdit = String.format("""
                {
                  "title": "Past Date Guard",
                  "purpose": "Academic Symposium",
                  "venueId": %d,
                  "eventDate": "%s",
                  "startTime": "10:00:00",
                  "endTime": "12:00:00",
                  "attendees": 80,
                  "reason": "Attempting past date"
                }
                """, venueA.getId(), LocalDate.now().minusDays(1));

        mockMvc.perform(put("/api/admin/bookings/" + booking.getId() + "/direct-manage")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directEdit))
                .andExpect(status().isBadRequest());

        Booking intact = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(origDate, intact.getEventDate());
    }
}
