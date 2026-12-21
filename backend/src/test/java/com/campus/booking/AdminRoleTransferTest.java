package com.campus.booking;

import com.campus.booking.dto.AdminTransferRequest;
import com.campus.booking.dto.AdminTransferTargetCheckResponse;
import com.campus.booking.dto.AuthResponse;
import com.campus.booking.dto.LoginRequest;
import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.service.AuthService;
import com.campus.booking.service.EmailService;
import com.campus.booking.service.EmailServiceImpl;
import com.campus.booking.service.EmailVerificationService;
import com.campus.booking.service.FirebaseTokenService;
import com.campus.booking.service.InMemoryOtpChallengeStore;
import com.campus.booking.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class AdminRoleTransferTest {

    private Map<Long, User> usersById;
    private List<Notification> notifications;
    private List<NotificationEmailPayload> sentEmails;
    private String lastTransferOtp;
    private AuthService authService;
    private EmailVerificationService emailVerificationService;
    private JwtService jwtService;
    private BCryptPasswordEncoder encoder;

    private User admin;
    private User activeFaculty;
    private User rejectedUser;

    @BeforeEach
    void setUp() {
        usersById = new LinkedHashMap<>();
        notifications = new ArrayList<>();
        sentEmails = new ArrayList<>();
        encoder = new BCryptPasswordEncoder();
        AtomicLong idGen = new AtomicLong(1);

        UserRepository userRepo = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "count":
                            return (long) usersById.size();
                        case "countByRole":
                            String cr = (String) args[0];
                            return usersById.values().stream().filter(u -> cr.equals(u.getRole())).count();
                        case "existsByEmailIgnoreCase":
                            String e = ((String) args[0]).toLowerCase();
                            return usersById.values().stream().anyMatch(u -> e.equalsIgnoreCase(u.getEmail()));
                        case "existsByStaffIdIgnoreCase":
                            String s = (String) args[0];
                            return usersById.values().stream().anyMatch(u -> u.getStaffId() != null && s.equalsIgnoreCase(u.getStaffId()));
                        case "findByEmailIgnoreCase":
                            String fe = ((String) args[0]).toLowerCase();
                            return usersById.values().stream().filter(u -> fe.equalsIgnoreCase(u.getEmail())).findFirst();
                        case "findById":
                            return Optional.ofNullable(usersById.get(args[0]));
                        case "findByRoleAndIsActiveTrue":
                            String role = (String) args[0];
                            return usersById.values().stream()
                                    .filter(u -> role.equals(u.getRole()) && Boolean.TRUE.equals(u.getIsActive()))
                                    .toList();
                        case "save":
                            User u = (User) args[0];
                            if (u.getId() == null) {
                                u.setId(idGen.getAndIncrement());
                            }
                            usersById.put(u.getId(), u);
                            return u;
                        default:
                            throw new UnsupportedOperationException("Unexpected UserRepository call: " + method.getName());
                    }
                }
        );

        NotificationRepository notifRepo = (NotificationRepository) Proxy.newProxyInstance(
                NotificationRepository.class.getClassLoader(),
                new Class<?>[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    if ("save".equals(method.getName())) {
                        Notification n = (Notification) args[0];
                        notifications.add(n);
                        return n;
                    }
                    throw new UnsupportedOperationException("Unexpected NotificationRepository call: " + method.getName());
                }
        );

        BookingRepository bookingRepo = (BookingRepository) Proxy.newProxyInstance(
                BookingRepository.class.getClassLoader(),
                new Class<?>[]{BookingRepository.class},
                (proxy, method, args) -> List.of()
        );

        VenueRepository venueRepo = (VenueRepository) Proxy.newProxyInstance(
                VenueRepository.class.getClassLoader(),
                new Class<?>[]{VenueRepository.class},
                (proxy, method, args) -> 0L
        );

        EmailService emailService = new EmailService() {
            @Override public void sendNewBookingNotificationToReceptionist(com.campus.booking.entity.Booking booking) {}
            @Override public void sendBookingDecisionToFaculty(com.campus.booking.entity.Booking booking, String decision, String remarks) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public boolean sendAdminTransferVerificationCode(String toEmail, String fullName, String code) {
                lastTransferOtp = code;
                return true;
            }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
                sentEmails.add(payload);
            }
        };

        jwtService = new JwtService(
                "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                86400000L
        );

        NotificationService notificationService = new NotificationService(notifRepo, userRepo, emailService, "http://localhost:5173");
        emailVerificationService = new EmailVerificationService(
                new InMemoryOtpChallengeStore(Clock.systemUTC()),
                userRepo,
                emailService,
                Clock.systemUTC()
        );

        authService = new AuthService(
                userRepo,
                venueRepo,
                bookingRepo,
                encoder,
                jwtService,
                new FirebaseTokenService(),
                emailVerificationService,
                notificationService
        );
        ReflectionTestUtils.setField(authService, "registrationVerificationEnabled", true);
        ReflectionTestUtils.setField(authService, "facultyApprovalRequired", true);

        admin = new User("admin@ksit.edu.in", encoder.encode("AdminPass1"), "Primary Admin", "ADM-001", "Administration", "System Administrator", "9876543210", "ROLE_ADMIN");
        admin.setIsActive(true);
        admin.setApprovalStatus("APPROVED");
        admin.setProfileCompleted(true);
        userRepo.save(admin);

        activeFaculty = new User("faculty@ksit.edu.in", encoder.encode("FacultyPass1"), "Dr. Kavitha R", "FAC-101", "CSE", "Professor", "9876500001", "ROLE_FACULTY");
        activeFaculty.setIsActive(true);
        activeFaculty.setApprovalStatus("APPROVED");
        activeFaculty.setProfileCompleted(true);
        userRepo.save(activeFaculty);

        rejectedUser = new User("rejected@ksit.edu.in", encoder.encode("FacultyPass1"), "Declined User", "FAC-999", "ECE", "Lecturer", "9876500002", "ROLE_FACULTY");
        rejectedUser.setIsActive(false);
        rejectedUser.setApprovalStatus("REJECTED");
        rejectedUser.setProfileCompleted(true);
        userRepo.save(rejectedUser);
    }

    @Test
    void checkTransferTarget_evaluatesExistingNewSelfAndRejected() {
        AdminTransferTargetCheckResponse selfRes = authService.checkAdminTransferTarget(admin, "admin@ksit.edu.in");
        assertTrue(selfRes.exists());
        assertFalse(selfRes.eligible());

        AdminTransferTargetCheckResponse rejectedRes = authService.checkAdminTransferTarget(admin, "rejected@ksit.edu.in");
        assertTrue(rejectedRes.exists());
        assertFalse(rejectedRes.eligible());

        AdminTransferTargetCheckResponse facRes = authService.checkAdminTransferTarget(admin, "faculty@ksit.edu.in");
        assertTrue(facRes.exists());
        assertTrue(facRes.eligible());
        assertEquals("Dr. Kavitha R", facRes.fullName());

        AdminTransferTargetCheckResponse newRes = authService.checkAdminTransferTarget(admin, "incoming@ksit.edu.in");
        assertFalse(newRes.exists());
        assertTrue(newRes.eligible());
    }

    @Test
    void transferToNewAccount_requiresValidPasswordAndOtp_thenTransfersAndNotifies() {
        emailVerificationService.sendAdminTransferCode(admin.getEmail(), admin.getFullName());
        assertNotNull(lastTransferOtp);

        // Wrong current admin password rejected
        AdminTransferRequest wrongPwdReq = new AdminTransferRequest();
        wrongPwdReq.setTargetEmail("incoming@ksit.edu.in");
        wrongPwdReq.setTargetFullName("Dr. Incoming Admin");
        wrongPwdReq.setTargetPhone("9988776655");
        wrongPwdReq.setNewAdminPassword("NewAdmin123");
        wrongPwdReq.setCurrentPassword("WrongPass1");
        wrongPwdReq.setVerificationCode(lastTransferOtp);
        assertThrows(BadRequestException.class, () -> authService.transferAdminRole(admin, wrongPwdReq));

        // Invalid OTP rejected
        AdminTransferRequest badOtpReq = new AdminTransferRequest();
        badOtpReq.setTargetEmail("incoming@ksit.edu.in");
        badOtpReq.setTargetFullName("Dr. Incoming Admin");
        badOtpReq.setTargetPhone("9988776655");
        badOtpReq.setNewAdminPassword("NewAdmin123");
        badOtpReq.setCurrentPassword("AdminPass1");
        badOtpReq.setVerificationCode("000000");
        assertThrows(BadRequestException.class, () -> authService.transferAdminRole(admin, badOtpReq));

        // Pre-verify OTP and complete transfer to brand-new admin email
        emailVerificationService.verifyAdminTransferCode(admin.getEmail(), lastTransferOtp);

        AdminTransferRequest validReq = new AdminTransferRequest();
        validReq.setTargetEmail("incoming@ksit.edu.in");
        validReq.setTargetFullName("Dr. Incoming Admin");
        validReq.setTargetPhone("9988776655");
        validReq.setNewAdminPassword("NewAdmin123");
        validReq.setCurrentPassword("AdminPass1");
        validReq.setVerificationCode(lastTransferOtp);

        AuthResponse res = authService.transferAdminRole(admin, validReq);
        assertNotNull(res.getToken());
        assertEquals("ROLE_FACULTY", res.getUser().getRole());
        assertEquals("APPROVED", res.getUser().getApprovalStatus());
        assertEquals("ROLE_FACULTY", admin.getRole());

        // Single-use OTP should now fail if reused
        assertThrows(BadRequestException.class, () -> authService.transferAdminRole(admin, validReq));

        // New admin can log in as ROLE_ADMIN
        LoginRequest newLogin = new LoginRequest();
        newLogin.setEmail("incoming@ksit.edu.in");
        newLogin.setPassword("NewAdmin123");
        AuthResponse newAdminSession = authService.login(newLogin);
        assertEquals("ROLE_ADMIN", newAdminSession.getUser().getRole());
        assertNotNull(newAdminSession.getToken());

        // Notifications & emails dispatched to both users without leaking passwords or OTPs
        assertEquals(2, notifications.size());
        assertEquals(2, sentEmails.size());
        assertEquals("ADMIN_ROLE_TRANSFERRED_IN", sentEmails.get(0).notificationType());
        assertEquals("ADMIN_ROLE_TRANSFERRED_OUT", sentEmails.get(1).notificationType());

        EmailServiceImpl renderer = new EmailServiceImpl();
        String inHtml = renderer.renderNotificationEmailHtml(sentEmails.get(0));
        String outHtml = renderer.renderNotificationEmailHtml(sentEmails.get(1));
        assertTrue(inHtml.contains("Administrator Role Assigned"));
        assertTrue(outHtml.contains("Administrator Role Transferred"));
        assertFalse(inHtml.contains("NewAdmin123"));
        assertFalse(inHtml.contains(lastTransferOtp));
        assertFalse(outHtml.contains("AdminPass1"));
    }

    @Test
    void transferToExistingFaculty_elevatesFacultyAndDemotesFormerAdmin() {
        emailVerificationService.sendAdminTransferCode(admin.getEmail(), admin.getFullName());

        AdminTransferRequest req = new AdminTransferRequest();
        req.setTargetEmail("faculty@ksit.edu.in");
        req.setCurrentPassword("AdminPass1");
        req.setVerificationCode(lastTransferOtp);

        AuthResponse res = authService.transferAdminRole(admin, req);
        assertEquals("ROLE_FACULTY", res.getUser().getRole());
        assertEquals("ROLE_ADMIN", activeFaculty.getRole());
        assertTrue(activeFaculty.getIsActive());
        assertEquals("APPROVED", activeFaculty.getApprovalStatus());

        // Former admin still holds faculty access, can no longer perform admin actions
        assertThrows(BadRequestException.class, () -> authService.checkAdminTransferTarget(admin, "someone@ksit.edu.in"));
    }
}
