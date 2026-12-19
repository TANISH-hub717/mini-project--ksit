package com.campus.booking;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.*;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.service.EmailService;
import com.campus.booking.service.EmailServiceImpl;
import com.campus.booking.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NotificationEmailTest {

    private List<Notification> savedNotifications;
    private List<NotificationEmailPayload> sentPayloads;
    private List<User> activeAdmins;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        savedNotifications = new ArrayList<>();
        sentPayloads = new ArrayList<>();
        activeAdmins = new ArrayList<>();

        User admin = new User("admin@ksit.edu.in", "hash", "Campus Administrator", "ADM-01", "Admin", "Admin", null, "ROLE_ADMIN");
        admin.setId(1L);
        activeAdmins.add(admin);

        NotificationRepository notificationRepository = (NotificationRepository) Proxy.newProxyInstance(
                NotificationRepository.class.getClassLoader(),
                new Class<?>[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    if ("save".equals(method.getName())) {
                        Notification n = (Notification) args[0];
                        savedNotifications.add(n);
                        return n;
                    }
                    throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );

        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("findByRoleAndIsActiveTrue".equals(method.getName())) {
                        return activeAdmins;
                    }
                    throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );

        EmailService emailService = new EmailService() {
            @Override public void sendNewBookingNotificationToReceptionist(Booking booking) {}
            @Override public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
                sentPayloads.add(payload);
            }
        };

        notificationService = new NotificationService(
                notificationRepository,
                userRepository,
                emailService,
                "http://localhost:5173/"
        );
    }

    private Booking sampleBooking(boolean wholeDay) {
        User faculty = new User("prof@ksit.edu.in", "hash", "Prof. Rajesh", "FAC-01", "CSE", "Associate Professor", null, "ROLE_FACULTY");
        faculty.setId(2L);

        Venue venue = new Venue();
        venue.setId(10L);
        venue.setName("Main Auditorium");
        venue.setType(VenueType.AUDITORIUM);

        DepartmentCell dept = new DepartmentCell();
        dept.setId(5L);
        dept.setName("Computer Science & Engineering");

        Booking booking = new Booking();
        booking.setId(42L);
        booking.setBookingReference("KSIT-201226-AUD-0001");
        booking.setTitle("AI Innovation Symposium");
        booking.setPurpose("Annual student AI seminar");
        booking.setUser(faculty);
        booking.setVenue(venue);
        booking.setDepartmentCell(dept);
        booking.setEventDate(LocalDate.of(2026, 12, 20));
        booking.setWholeDay(wholeDay);
        booking.setStartTime(LocalTime.of(9, 0));
        booking.setEndTime(LocalTime.of(13, 30));
        booking.setAttendees(180);
        booking.setStatus(BookingStatus.PENDING);
        return booking;
    }

    @Test
    void notifyAdmins_sendsBookingAndChangeRequestEmailsWithProperLinks() {
        Booking booking = sampleBooking(false);

        notificationService.notifyAdmins(
                booking,
                "New Booking Request: AI Innovation Symposium",
                "Prof. Rajesh submitted a booking request.",
                "BOOKING_SUBMITTED"
        );
        notificationService.notifyAdmins(
                booking,
                "Postponement Request: AI Innovation Symposium",
                "Prof. Rajesh requested postponement.",
                "POSTPONEMENT_REQUESTED"
        );

        assertEquals(2, savedNotifications.size());
        assertEquals(2, sentPayloads.size());

        NotificationEmailPayload submittedPayload = sentPayloads.get(0);
        assertEquals("admin@ksit.edu.in", submittedPayload.recipientEmail());
        assertTrue(submittedPayload.recipientIsAdmin());
        assertEquals("http://localhost:5173/admin/requests", submittedPayload.actionUrl());
        assertEquals("20 Dec 2026", submittedPayload.eventDate());
        assertEquals("09:00 - 13:30", submittedPayload.slotText());
        assertEquals("Main Auditorium", submittedPayload.venueName());

        NotificationEmailPayload changePayload = sentPayloads.get(1);
        assertEquals("http://localhost:5173/admin/change-requests", changePayload.actionUrl());
    }

    @Test
    void notifyUser_sendsFacultyEmailWithBookingDeepLinkAndWholeDayText() {
        Booking booking = sampleBooking(true);
        booking.setStatus(BookingStatus.APPROVED);

        notificationService.notifyUser(
                booking.getUser(),
                booking,
                "Booking Approved: AI Innovation Symposium",
                "Your booking has been approved by administration.",
                "BOOKING_APPROVED"
        );

        assertEquals(1, savedNotifications.size());
        assertEquals(1, sentPayloads.size());

        NotificationEmailPayload p = sentPayloads.get(0);
        assertEquals("prof@ksit.edu.in", p.recipientEmail());
        assertFalse(p.recipientIsAdmin());
        assertEquals("http://localhost:5173/bookings?bookingId=42", p.actionUrl());
        assertEquals("Whole Day (00:00 - 23:59)", p.slotText());
        assertEquals("APPROVED", p.bookingStatus());

        // Also ensure EmailServiceImpl handles simulated console dispatch safely without throwing
        EmailServiceImpl realEmailService = new EmailServiceImpl();
        assertDoesNotThrow(() -> realEmailService.sendPortalNotificationEmail(p));
    }

    @Test
    void notifyAdmins_sendsFacultyDetailEditAndCancellationEmails() {
        Booking booking = sampleBooking(false);
        booking.setStatus(BookingStatus.APPROVED);

        notificationService.notifyAdmins(
                booking,
                "Event Details Updated: AI Innovation Symposium",
                "Prof. Rajesh updated event details.",
                "DETAILS_EDITED"
        );
        notificationService.notifyAdmins(
                booking,
                "Booking Cancelled by Faculty: AI Innovation Symposium",
                "Prof. Rajesh cancelled their pending booking.",
                "BOOKING_CANCELLED_BY_FACULTY"
        );

        assertEquals(2, savedNotifications.size());
        assertEquals(2, sentPayloads.size());
        assertEquals("http://localhost:5173/admin/requests", sentPayloads.get(0).actionUrl());
        assertEquals("DETAILS_EDITED", sentPayloads.get(0).notificationType());
        assertEquals("http://localhost:5173/admin/requests", sentPayloads.get(1).actionUrl());
        assertEquals("BOOKING_CANCELLED_BY_FACULTY", sentPayloads.get(1).notificationType());
    }

    @Test
    void notifyAdminsOfFacultyRegistration_formatsStructuredEmailAndOmitsMissingStaffId() {
        User facultyWithId = new User("dr.asha@ksit.edu.in", "secretHash", "Dr. Asha Rao", "FAC-204", "CSE", "Associate Professor", "9876543210", "ROLE_FACULTY");
        User facultyWithoutId = new User("mr.kiran@ksit.edu.in", "secretHash", "Mr. Kiran", null, "ECE", "Assistant Professor", "9876543211", "ROLE_FACULTY");

        notificationService.notifyAdminsOfFacultyRegistration(facultyWithId, "Email & Password");
        notificationService.notifyAdminsOfFacultyRegistration(facultyWithoutId, "Google Sign-In");

        assertEquals(2, savedNotifications.size());
        assertEquals(2, sentPayloads.size());

        NotificationEmailPayload pWithId = sentPayloads.get(0);
        assertEquals("New Faculty Registration — Approval Required", pWithId.title());
        assertEquals("http://localhost:5173/admin/faculty", pWithId.actionUrl());
        assertEquals("Email & Password", pWithId.registrationMethod());
        assertEquals("FAC-204", pWithId.facultyStaffId());
        assertEquals("Associate Professor", pWithId.facultyDesignation());

        NotificationEmailPayload pWithoutId = sentPayloads.get(1);
        assertEquals("Google Sign-In", pWithoutId.registrationMethod());
        assertNull(pWithoutId.facultyStaffId());

        // Verify HTML and plain text render via EmailServiceImpl
        EmailServiceImpl renderer = new EmailServiceImpl();
        String plainWithId = renderer.buildAdminFacultyRegistrationPlainText(pWithId);
        String htmlWithId = renderer.buildAdminFacultyRegistrationHtml(pWithId);
        assertTrue(plainWithId.contains("Full Name: Dr. Asha Rao"));
        assertTrue(plainWithId.contains("Department: CSE"));
        assertTrue(plainWithId.contains("Email Address: dr.asha@ksit.edu.in"));
        assertTrue(plainWithId.contains("Designation: Associate Professor"));
        assertTrue(plainWithId.contains("Faculty ID: FAC-204"));
        assertTrue(plainWithId.contains("Registration Method: Email & Password"));
        assertTrue(plainWithId.contains("Account Status: Pending Approval"));
        assertTrue(plainWithId.contains("http://localhost:5173/admin/faculty"));
        assertFalse(plainWithId.contains("secretHash"));
        assertTrue(htmlWithId.contains("Faculty ID"));
        assertTrue(htmlWithId.contains("FAC-204"));

        String plainWithoutId = renderer.buildAdminFacultyRegistrationPlainText(pWithoutId);
        String htmlWithoutId = renderer.buildAdminFacultyRegistrationHtml(pWithoutId);
        assertTrue(plainWithoutId.contains("Registration Method: Google Sign-In"));
        assertFalse(plainWithoutId.contains("Faculty ID"));
        assertFalse(plainWithoutId.contains("null"));
        assertFalse(htmlWithoutId.contains("Faculty ID"));
        assertFalse(htmlWithoutId.contains("null"));
    }

    @Test
    void emailFailureDoesNotPreventInAppNotificationCreation() {
        NotificationRepository failingEmailNotifRepo = (NotificationRepository) Proxy.newProxyInstance(
                NotificationRepository.class.getClassLoader(),
                new Class<?>[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    if ("save".equals(method.getName())) {
                        Notification n = (Notification) args[0];
                        savedNotifications.add(n);
                        return n;
                    }
                    throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );
        UserRepository adminRepo = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> "findByRoleAndIsActiveTrue".equals(method.getName()) ? activeAdmins : List.of()
        );
        EmailService throwingEmailService = new EmailService() {
            @Override public void sendNewBookingNotificationToReceptionist(Booking booking) {}
            @Override public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) { return false; }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) { return false; }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
                throw new RuntimeException("SMTP server unavailable");
            }
        };

        NotificationService resilientService = new NotificationService(
                failingEmailNotifRepo,
                adminRepo,
                throwingEmailService,
                "http://localhost:5173"
        );

        User faculty = new User("prof2@ksit.edu.in", "hash", "Prof. Meena", null, "ISE", "Professor", "9876543210", "ROLE_FACULTY");
        assertDoesNotThrow(() -> resilientService.notifyAdminsOfFacultyRegistration(faculty, "Google Sign-In"));
        assertEquals(1, savedNotifications.size());
        assertEquals("FACULTY_REGISTRATION_PENDING", savedNotifications.get(0).getNotificationType());
    }
}
