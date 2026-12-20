package com.campus.booking;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.*;
import com.campus.booking.repository.EventChangeRequestRepository;
import com.campus.booking.repository.EventHistoryRepository;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.service.EmailService;
import com.campus.booking.service.EmailServiceImpl;
import com.campus.booking.service.NotificationService;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

@SuppressWarnings("null")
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
    void notifyAdmins_sendsBookingAndChangeRequestEmailsWithProperLinksAndFormatting() {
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
                "Prof. Rajesh requested postponement for KSIT-201226-AUD-0001. Reason: Speaker rescheduled keynote",
                "POSTPONEMENT_REQUESTED"
        );

        assertEquals(2, savedNotifications.size());
        assertEquals(2, sentPayloads.size());

        NotificationEmailPayload submittedPayload = sentPayloads.get(0);
        assertEquals("admin@ksit.edu.in", submittedPayload.recipientEmail());
        assertTrue(submittedPayload.recipientIsAdmin());
        assertEquals("http://localhost:5173/admin/requests", submittedPayload.actionUrl());
        assertEquals("20 December 2026", submittedPayload.eventDate());
        assertEquals("09:00 AM – 01:30 PM", submittedPayload.slotText());
        assertEquals("Main Auditorium", submittedPayload.venueName());

        EmailServiceImpl renderer = new EmailServiceImpl();
        String submittedHtml = renderer.renderNotificationEmailHtml(submittedPayload);
        assertTrue(submittedHtml.contains("KSIT Campus Venue Booking System"));
        assertTrue(submittedHtml.contains("Administrator Action Required"));
        assertTrue(submittedHtml.contains("cid:ksitLogo"));
        assertTrue(submittedHtml.contains("KSIT-201226-AUD-0001"));
        assertTrue(submittedHtml.contains("20 December 2026"));
        assertTrue(submittedHtml.contains("09:00 AM – 01:30 PM"));
        assertFalse(submittedHtml.contains("KSIT Portal"));
        assertFalse(submittedHtml.contains("Venue Portal"));

        NotificationEmailPayload changePayload = sentPayloads.get(1);
        assertEquals("http://localhost:5173/admin/change-requests", changePayload.actionUrl());
        assertEquals("Speaker rescheduled keynote", changePayload.reasonText());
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
        assertEquals("Whole Day", p.slotText());
        assertEquals("APPROVED", p.bookingStatus());

        EmailServiceImpl realEmailService = new EmailServiceImpl();
        String html = realEmailService.renderNotificationEmailHtml(p);
        assertTrue(html.contains("Approved &amp; Confirmed"));
        assertTrue(html.contains("Whole Day"));
        assertTrue(html.contains("KSIT Campus Venue Booking System"));
        assertDoesNotThrow(() -> realEmailService.sendPortalNotificationEmail(p));
    }

    @Test
    void changeRequestAndAdminDirectEdit_renderOriginalVsRequestedAndPreviousVsUpdatedBlocks() {
        Booking booking = sampleBooking(false);
        booking.setStatus(BookingStatus.APPROVED);

        Venue newVenue = new Venue();
        newVenue.setId(11L);
        newVenue.setName("Seminar Hall 2");
        newVenue.setType(VenueType.SEMINAR_HALL);

        EventChangeRequest pendingPostpone = new EventChangeRequest();
        pendingPostpone.setBooking(booking);
        pendingPostpone.setRequestType(ChangeRequestType.POSTPONEMENT);
        pendingPostpone.setStatus(ChangeRequestStatus.PENDING);
        pendingPostpone.setCurrentVenue(booking.getVenue());
        pendingPostpone.setCurrentEventDate(booking.getEventDate());
        pendingPostpone.setCurrentStartTime(booking.getStartTime());
        pendingPostpone.setCurrentEndTime(booking.getEndTime());
        pendingPostpone.setCurrentAttendees(booking.getAttendees());
        pendingPostpone.setCurrentWholeDay(false);
        pendingPostpone.setProposedVenue(newVenue);
        pendingPostpone.setProposedEventDate(LocalDate.of(2026, 12, 22));
        pendingPostpone.setProposedStartTime(LocalTime.of(18, 15));
        pendingPostpone.setProposedEndTime(LocalTime.of(21, 15));
        pendingPostpone.setProposedAttendees(220);
        pendingPostpone.setProposedWholeDay(false);
        pendingPostpone.setReason("Chief guest flight delayed to evening");

        EventHistory adminEditHistory = new EventHistory(
                booking,
                "ADMIN_DIRECT_EDIT",
                "Main Auditorium on 20 December 2026 (09:00 AM – 01:30 PM) | 180 attendees",
                "Seminar Hall 2 on 22 December 2026 (06:15 PM – 09:15 PM) | 220 attendees",
                activeAdmins.get(0),
                "Campus Administrator",
                "ROLE_ADMIN",
                "Maintenance scheduled in Main Auditorium"
        );

        NotificationRepository notifRepo = (NotificationRepository) Proxy.newProxyInstance(
                NotificationRepository.class.getClassLoader(),
                new Class<?>[]{NotificationRepository.class},
                (proxy, method, args) -> "save".equals(method.getName()) ? args[0] : null
        );
        UserRepository adminRepo = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> "findByRoleAndIsActiveTrue".equals(method.getName()) ? activeAdmins : List.of()
        );
        EventChangeRequestRepository changeRepo = (EventChangeRequestRepository) Proxy.newProxyInstance(
                EventChangeRequestRepository.class.getClassLoader(),
                new Class<?>[]{EventChangeRequestRepository.class},
                (proxy, method, args) -> "findByBookingIdAndStatus".equals(method.getName()) ? List.of(pendingPostpone) : List.of()
        );
        EventHistoryRepository historyRepo = (EventHistoryRepository) Proxy.newProxyInstance(
                EventHistoryRepository.class.getClassLoader(),
                new Class<?>[]{EventHistoryRepository.class},
                (proxy, method, args) -> "findByBookingIdOrderByCreatedAtDescIdDesc".equals(method.getName()) ? List.of(adminEditHistory) : List.of()
        );

        List<NotificationEmailPayload> captured = new ArrayList<>();
        EmailService captureEmailService = new EmailService() {
            @Override public void sendNewBookingNotificationToReceptionist(Booking b) {}
            @Override public void sendBookingDecisionToFaculty(Booking b, String d, String r) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) { captured.add(payload); }
        };

        NotificationService richService = new NotificationService(
                notifRepo, adminRepo, captureEmailService, changeRepo, historyRepo, "http://localhost:5173"
        );

        richService.notifyAdmins(
                booking,
                "Postponement Request: AI Innovation Symposium",
                "Prof. Rajesh requested postponement for KSIT-201226-AUD-0001. Reason: Chief guest flight delayed to evening",
                "POSTPONEMENT_REQUESTED"
        );
        richService.notifyUser(
                booking.getUser(),
                booking,
                "Event Updated by Administrator",
                "Administrator updated \"AI Innovation Symposium\" (KSIT-201226-AUD-0001). Reason: Maintenance scheduled in Main Auditorium",
                "ADMIN_DIRECT_EDIT"
        );

        EmailServiceImpl renderer = new EmailServiceImpl();

        String postponeHtml = renderer.renderNotificationEmailHtml(captured.get(0));
        assertTrue(postponeHtml.contains("Awaiting Administrator Review"));
        assertTrue(postponeHtml.contains("Original Booking Information"));
        assertTrue(postponeHtml.contains("Requested Change"));
        assertTrue(postponeHtml.contains("22 December 2026"));
        assertTrue(postponeHtml.contains("06:15 PM – 09:15 PM"));
        assertTrue(postponeHtml.contains("Chief guest flight delayed to evening"));

        String adminEditHtml = renderer.renderNotificationEmailHtml(captured.get(1));
        assertTrue(adminEditHtml.contains("Event Updated by Administrator"));
        assertTrue(adminEditHtml.contains("An administrator has modified an existing booking"));
        assertTrue(adminEditHtml.contains("Previous Booking Details"));
        assertTrue(adminEditHtml.contains("Updated Booking Details"));
        assertTrue(adminEditHtml.contains("Main Auditorium on 20 December 2026"));
        assertTrue(adminEditHtml.contains("Seminar Hall 2 on 22 December 2026"));
        assertTrue(adminEditHtml.contains("Maintenance scheduled in Main Auditorium"));
    }

    @Test
    void bookingRejection_displaysClearRejectionReasonOutsideParagraph() {
        Booking booking = sampleBooking(false);
        booking.setStatus(BookingStatus.REJECTED);
        booking.setRejectionReason("Main Auditorium has accreditation inspection scheduled.");

        notificationService.notifyUser(
                booking.getUser(),
                booking,
                "Booking Rejected: AI Innovation Symposium",
                "Your booking \"AI Innovation Symposium\" (KSIT-201226-AUD-0001) was rejected. Reason: Main Auditorium has accreditation inspection scheduled.",
                "BOOKING_REJECTED"
        );

        EmailServiceImpl renderer = new EmailServiceImpl();
        NotificationEmailPayload payload = sentPayloads.get(0);
        String html = renderer.renderNotificationEmailHtml(payload);
        String subject = renderer.resolveEmailSubject(payload);

        assertTrue(subject.contains("Booking Request Declined"));
        assertTrue(html.contains("Status: Rejected"));
        assertTrue(html.contains("Rejection Reason"));
        assertTrue(html.contains("Main Auditorium has accreditation inspection scheduled."));
        assertTrue(html.contains("KSIT Campus Venue Booking System"));
    }

    @Test
    void facultyAccountApproval_usesExactSystemNameAndZeroPortalBrandLeak() {
        User faculty = new User("dr.asha@ksit.edu.in", "secretHash", "Dr. Asha Rao", "FAC-204", "CSE", "Associate Professor", "9876543210", "ROLE_FACULTY");
        notificationService.notifyFacultyOfAccountDecision(faculty, true, null);

        assertEquals(1, sentPayloads.size());
        NotificationEmailPayload payload = sentPayloads.get(0);
        assertEquals("Faculty Account Approved — Welcome to KSIT Campus Venue Booking System", payload.title());
        assertEquals("http://localhost:5173/login", payload.actionUrl());

        EmailServiceImpl renderer = new EmailServiceImpl();
        String subject = renderer.resolveEmailSubject(payload);
        String html = renderer.renderNotificationEmailHtml(payload);
        String plain = renderer.renderNotificationEmailPlainText(payload);

        assertEquals("Faculty Account Approved — Welcome to KSIT Campus Venue Booking System", subject);
        assertTrue(html.contains("Faculty Account Approved — Welcome to KSIT Campus Venue Booking System"));
        assertTrue(html.contains("Sign In to KSIT Campus Venue Booking System"));
        assertTrue(plain.contains("KSIT Campus Venue Booking System"));
        assertFalse(html.contains("KSIT Portal"));
        assertFalse(html.contains("Venue Portal"));
        assertFalse(plain.contains("KSIT Portal"));
        assertFalse(plain.contains("Venue Portal"));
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

        NotificationEmailPayload pWithoutId = sentPayloads.get(1);
        assertEquals("Google Sign-In", pWithoutId.registrationMethod());
        assertNull(pWithoutId.facultyStaffId());

        EmailServiceImpl renderer = new EmailServiceImpl();
        String plainWithId = renderer.buildAdminFacultyRegistrationPlainText(pWithId);
        String htmlWithId = renderer.buildAdminFacultyRegistrationHtml(pWithId);
        assertTrue(plainWithId.contains("Full Name: Dr. Asha Rao"));
        assertTrue(plainWithId.contains("Faculty ID: FAC-204"));
        assertTrue(plainWithId.contains("KSIT Campus Venue Booking System"));
        assertFalse(plainWithId.contains("secretHash"));
        assertTrue(htmlWithId.contains("Faculty ID"));
        assertTrue(htmlWithId.contains("FAC-204"));
        assertTrue(htmlWithId.contains("cid:ksitLogo"));
        assertTrue(htmlWithId.contains("Review Pending Faculty Registrations"));

        String plainWithoutId = renderer.buildAdminFacultyRegistrationPlainText(pWithoutId);
        String htmlWithoutId = renderer.buildAdminFacultyRegistrationHtml(pWithoutId);
        assertTrue(plainWithoutId.contains("Registration Method: Google Sign-In"));
        assertFalse(plainWithoutId.contains("Faculty ID"));
        assertFalse(plainWithoutId.contains("null"));
        assertFalse(htmlWithoutId.contains("Faculty ID"));
        assertFalse(htmlWithoutId.contains("null"));
    }

    @Test
    void mimeMessageDispatch_attachesOfficialKsitLogoInlineAndRendersOtpTemplates() throws Exception {
        List<MimeMessage> sentMessages = new ArrayList<>();
        JavaMailSenderImpl mockSender = new JavaMailSenderImpl() {
            @Override
            public MimeMessage createMimeMessage() {
                return new MimeMessage(Session.getInstance(new Properties()));
            }

            @Override
            public void send(MimeMessage mimeMessage) {
                sentMessages.add(mimeMessage);
            }
        };

        EmailServiceImpl emailService = new EmailServiceImpl();
        ReflectionTestUtils.setField(emailService, "mailSender", mockSender);
        ReflectionTestUtils.setField(emailService, "mailHost", "smtp.example.test");
        ReflectionTestUtils.setField(emailService, "fromEmail", "noreply@ksit.edu.in");
        ReflectionTestUtils.setField(emailService, "mailEnabled", true);

        boolean deliveredReg = emailService.sendRegistrationVerificationCode("faculty@ksit.edu.in", "Prof. Rajesh", "482913");
        boolean deliveredPwd = emailService.sendPasswordChangeVerificationCode("faculty@ksit.edu.in", "Prof. Rajesh", "910247");

        assertTrue(deliveredReg);
        assertTrue(deliveredPwd);
        assertEquals(2, sentMessages.size());

        MimeMessage firstMsg = sentMessages.get(0);
        assertEquals("KSIT Campus Venue Booking System — Email Verification Code", firstMsg.getSubject());
        assertTrue(hasInlineCidAttachment(firstMsg, "ksitLogo"), "Official KSIT logo should be attached inline with Content-ID ksitLogo");

        String otpHtml = emailService.renderOtpVerificationHtml("Prof. Rajesh", "482913", false);
        assertTrue(otpHtml.contains("cid:ksitLogo"));
        assertTrue(otpHtml.contains("482913"));
        assertTrue(otpHtml.contains("2 minutes"));
        assertTrue(otpHtml.contains("KSIT Campus Venue Booking System"));
        assertFalse(otpHtml.contains("http://localhost"));
    }

    private boolean hasInlineCidAttachment(MimeMessage message, String expectedCid) throws Exception {
        Object content = message.getContent();
        return containsCid(content, expectedCid);
    }

    private boolean containsCid(Object partContent, String expectedCid) throws Exception {
        if (!(partContent instanceof Multipart multipart)) {
            return false;
        }
        for (int i = 0; i < multipart.getCount(); i++) {
            BodyPart part = multipart.getBodyPart(i);
            String[] cidHeaders = part.getHeader("Content-ID");
            if (cidHeaders != null) {
                for (String cid : cidHeaders) {
                    if (cid.contains(expectedCid)) {
                        return true;
                    }
                }
            }
            if (containsCid(part.getContent(), expectedCid)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void emailFailureDoesNotPreventInAppNotificationCreation() {
        NotificationRepository trackingRepo = (NotificationRepository) Proxy.newProxyInstance(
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
                trackingRepo,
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
