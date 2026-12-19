package com.campus.booking;

import com.campus.booking.dto.FacultyResponse;
import com.campus.booking.dto.LoginRequest;
import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.dto.RegisterRequest;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class FacultyApprovalTest {

    private Map<Long, User> usersById;
    private List<Notification> notifications;
    private List<NotificationEmailPayload> sentEmails;
    private String lastOtp;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        usersById = new LinkedHashMap<>();
        notifications = new ArrayList<>();
        sentEmails = new ArrayList<>();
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
                (proxy, method, args) -> {
                    if ("findByUserIdOrderByEventDateDescStartTimeDesc".equals(method.getName())) {
                        return List.of();
                    }
                    throw new UnsupportedOperationException("Unexpected BookingRepository call: " + method.getName());
                }
        );

        VenueRepository venueRepo = (VenueRepository) Proxy.newProxyInstance(
                VenueRepository.class.getClassLoader(),
                new Class<?>[]{VenueRepository.class},
                (proxy, method, args) -> 0L
        );

        EmailService emailService = new EmailService() {
            @Override public void sendNewBookingNotificationToReceptionist(com.campus.booking.entity.Booking booking) {}
            @Override public void sendBookingDecisionToFaculty(com.campus.booking.entity.Booking booking, String decision, String remarks) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) {
                lastOtp = code;
                return true;
            }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
                sentEmails.add(payload);
            }
        };

        JwtService jwtService = new JwtService(
                "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                86400000L
        );

        NotificationService notificationService = new NotificationService(notifRepo, userRepo, emailService, "http://localhost:5173");
        EmailVerificationService emailVerificationService = new EmailVerificationService(
                new InMemoryOtpChallengeStore(Clock.systemUTC()),
                userRepo,
                emailService,
                Clock.systemUTC()
        );

        authService = new AuthService(
                userRepo,
                venueRepo,
                bookingRepo,
                new BCryptPasswordEncoder(),
                jwtService,
                null,
                emailVerificationService,
                notificationService
        );
        ReflectionTestUtils.setField(authService, "registrationVerificationEnabled", false);
        ReflectionTestUtils.setField(authService, "facultyApprovalRequired", true);
        ReflectionTestUtils.setField(this, "emailVerificationService", emailVerificationService);
    }

    private EmailVerificationService emailVerificationService;

    @Test
    void bootstrapInitialAdmin_requiresEmailOtpVerification() {
        ReflectionTestUtils.setField(authService, "registrationVerificationEnabled", true);
        RegisterRequest adminReq = new RegisterRequest();
        adminReq.setEmail("rootadmin@ksit.edu.in");
        adminReq.setPassword("Admin@1234");
        adminReq.setFullName("Root Admin");
        adminReq.setPhone("9876543210");

        // Fails without OTP
        assertThrows(BadRequestException.class, () -> authService.bootstrapInitialAdmin(adminReq));

        // Send + verify OTP, then bootstrap succeeds
        emailVerificationService.sendRegistrationCode("rootadmin@ksit.edu.in", "Root Admin");
        assertNotNull(lastOtp);
        emailVerificationService.verifyCode("rootadmin@ksit.edu.in", lastOtp);
        adminReq.setVerificationCode(lastOtp);

        var res = authService.bootstrapInitialAdmin(adminReq);
        assertNotNull(res.getToken());
        assertEquals("ROLE_ADMIN", res.getUser().getRole());
    }

    @Test
    void firstTimeFacultyRegistrationRequiresAdminApprovalAndSendsNotificationsAndEmails() {
        RegisterRequest adminReg = new RegisterRequest();
        adminReg.setEmail("admin@ksit.edu.in");
        adminReg.setPassword("Admin@1234");
        adminReg.setFullName("Campus Admin");
        adminReg.setPhone("9876543210");
        var adminRes = authService.register(adminReg);
        assertNotNull(adminRes.getToken());
        assertEquals("APPROVED", adminRes.getUser().getApprovalStatus());
        User adminUser = usersById.get(adminRes.getUser().getId());

        RegisterRequest facReg = new RegisterRequest();
        facReg.setEmail("newfaculty@ksit.edu.in");
        facReg.setPassword("Faculty@1234");
        facReg.setFullName("Prof. Anita");
        facReg.setDepartment("CSE");
        facReg.setDesignation("Assistant Professor");
        facReg.setPhone("9876543211");
        var facRes = authService.register(facReg);

        assertNull(facRes.getToken());
        assertEquals("PENDING_APPROVAL", facRes.getUser().getApprovalStatus());
        assertFalse(facRes.getUser().getIsActive());

        assertTrue(notifications.stream().anyMatch(n ->
                n.getRecipient().getId().equals(adminUser.getId())
                        && "FACULTY_REGISTRATION_PENDING".equals(n.getNotificationType())
        ));
        assertTrue(sentEmails.stream().anyMatch(p ->
                "admin@ksit.edu.in".equals(p.recipientEmail())
                        && "FACULTY_REGISTRATION_PENDING".equals(p.notificationType())
                        && p.actionUrl().endsWith("/admin/faculty")
        ));

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("newfaculty@ksit.edu.in");
        loginReq.setPassword("Faculty@1234");
        BadRequestException ex = assertThrows(BadRequestException.class, () -> authService.login(loginReq));
        assertTrue(ex.getMessage().toLowerCase().contains("pending administrator approval"));

        sentEmails.clear();
        FacultyResponse approved = authService.approveFacultyByAdmin(facRes.getUser().getId(), adminUser);
        assertEquals("APPROVED", approved.getApprovalStatus());
        assertTrue(approved.getIsActive());

        assertTrue(notifications.stream().anyMatch(n ->
                n.getRecipient().getId().equals(facRes.getUser().getId())
                        && "FACULTY_REGISTRATION_APPROVED".equals(n.getNotificationType())
        ));
        assertTrue(sentEmails.stream().anyMatch(p ->
                "newfaculty@ksit.edu.in".equals(p.recipientEmail())
                        && "FACULTY_REGISTRATION_APPROVED".equals(p.notificationType())
                        && p.actionUrl().endsWith("/login")
        ));

        var loggedIn = authService.login(loginReq);
        assertNotNull(loggedIn.getToken());
        assertEquals("APPROVED", loggedIn.getUser().getApprovalStatus());
    }

    @Test
    void registrationAndBootstrap_requireTenDigitPhone() {
        RegisterRequest missingPhone = new RegisterRequest();
        missingPhone.setEmail("nophone@ksit.edu.in");
        missingPhone.setPassword("Faculty@1234");
        missingPhone.setFullName("No Phone");
        assertThrows(BadRequestException.class, () -> authService.register(missingPhone));
        assertThrows(BadRequestException.class, () -> authService.bootstrapInitialAdmin(missingPhone));

        missingPhone.setPhone("12345");
        assertThrows(BadRequestException.class, () -> authService.register(missingPhone));
        assertThrows(BadRequestException.class, () -> authService.bootstrapInitialAdmin(missingPhone));
    }
}
