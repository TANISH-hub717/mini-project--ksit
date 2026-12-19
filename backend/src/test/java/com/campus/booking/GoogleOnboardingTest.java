package com.campus.booking;

import com.campus.booking.dto.*;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class GoogleOnboardingTest {

    private Map<Long, User> usersById;
    private List<Notification> notifications;
    private List<NotificationEmailPayload> sentEmails;
    private String lastPasswordOtp;
    private MutableClock clock;
    private User adminUser;
    private AuthService authService;
    private EmailVerificationService emailVerificationService;
    private Map<String, FirebaseTokenService.FirebaseUserData> stubTokens;

    static class MutableClock extends Clock {
        private Instant instant = Instant.parse("2026-12-19T16:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
        void advanceSeconds(long seconds) { instant = instant.plusSeconds(seconds); }
    }

    @BeforeEach
    void setUp() {
        usersById = new LinkedHashMap<>();
        notifications = new ArrayList<>();
        sentEmails = new ArrayList<>();
        stubTokens = new HashMap<>();
        clock = new MutableClock();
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
                        case "findByFirebaseUid":
                            String uid = (String) args[0];
                            return usersById.values().stream().filter(u -> uid.equals(u.getFirebaseUid())).findFirst();
                        case "findById":
                            return Optional.ofNullable(usersById.get(args[0]));
                        case "findByRoleAndIsActiveTrue":
                            String role = (String) args[0];
                            return usersById.values().stream()
                                    .filter(u -> role.equals(u.getRole()) && Boolean.TRUE.equals(u.getIsActive()))
                                    .toList();
                        case "save":
                            User u = (User) args[0];
                            if (u.getId() == null) u.setId(idGen.getAndIncrement());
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
            @Override public void sendNewBookingNotificationToReceptionist(Booking booking) {}
            @Override public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {}
            @Override public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) { return true; }
            @Override public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) {
                lastPasswordOtp = code;
                return true;
            }
            @Override public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
                sentEmails.add(payload);
            }
        };

        FirebaseTokenService firebaseTokenService = new FirebaseTokenService() {
            @Override
            public FirebaseUserData verifyToken(String idToken) {
                FirebaseUserData data = stubTokens.get(idToken);
                if (data == null) throw new BadRequestException("Invalid Firebase token");
                return data;
            }
        };

        JwtService jwtService = new JwtService(
                "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                86400000L
        );

        NotificationService notificationService = new NotificationService(notifRepo, userRepo, emailService, "http://localhost:5173");
        emailVerificationService = new EmailVerificationService(
                new InMemoryOtpChallengeStore(clock),
                userRepo,
                emailService,
                clock
        );

        authService = new AuthService(
                userRepo,
                venueRepo,
                bookingRepo,
                new BCryptPasswordEncoder(),
                jwtService,
                firebaseTokenService,
                emailVerificationService,
                notificationService
        );
        ReflectionTestUtils.setField(authService, "registrationVerificationEnabled", true);
        ReflectionTestUtils.setField(authService, "facultyApprovalRequired", true);

        // Seed existing Admin so new Google sign-ins get ROLE_FACULTY
        adminUser = new User("admin@ksit.edu.in", new BCryptPasswordEncoder().encode("Admin@1234"),
                "KSIT Admin", "ADM-01", "Administration", "System Admin", "9999999999", "ROLE_ADMIN");
        adminUser.setId(idGen.getAndIncrement());
        adminUser.setIsActive(true);
        adminUser.setApprovalStatus("APPROVED");
        adminUser.setProfileCompleted(true);
        usersById.put(adminUser.getId(), adminUser);
    }

    @Test
    void fullGoogleOnboardingLifecycle_enforcesProfileOtpApprovalAndPreventsDuplicates() {
        stubTokens.put("google-token-1", new FirebaseTokenService.FirebaseUserData(
                "fb-google-100", "new.google@ksit.edu.in", "Dr. Maya Google", true, Instant.now()));

        // 1. First Google sign-in creates incomplete onboarding account and does NOT notify admin yet
        AuthResponse firstSync = authService.syncWithFirebase(new FirebaseSyncRequest("google-token-1"));
        assertNotNull(firstSync.getToken());
        assertFalse(Boolean.TRUE.equals(firstSync.getUser().getProfileCompleted()));
        assertFalse(Boolean.TRUE.equals(firstSync.getUser().getPasswordConfigured()));
        assertEquals("PENDING_APPROVAL", firstSync.getUser().getApprovalStatus());
        assertTrue(notifications.isEmpty());
        assertTrue(sentEmails.isEmpty());

        User incompleteUser = usersById.get(firstSync.getUser().getId());
        UserPrincipal onboardingPrincipal = new UserPrincipal(incompleteUser);
        assertTrue(onboardingPrincipal.isOnboarding());
        assertEquals(List.of("ROLE_ONBOARDING"),
                onboardingPrincipal.getAuthorities().stream().map(a -> a.getAuthority()).toList());

        // Admin cannot prematurely approve an incomplete onboarding profile
        assertThrows(BadRequestException.class,
                () -> authService.approveFacultyByAdmin(incompleteUser.getId(), adminUser));

        // 2. Partial onboarding draft saves and repeated Google sign-in resumes without duplicate accounts or emails
        GoogleOnboardingDraftRequest draft = new GoogleOnboardingDraftRequest();
        draft.setFullName("Dr. Maya S.");
        draft.setDepartment("Computer Science & Engineering");
        draft.setPhone("9876501234");
        authService.saveOnboardingDraft(incompleteUser, draft);

        long userCountBeforeRepeat = usersById.size();
        AuthResponse repeatSync = authService.syncWithFirebase(new FirebaseSyncRequest("google-token-1"));
        assertEquals(userCountBeforeRepeat, usersById.size());
        assertEquals("Dr. Maya S.", repeatSync.getUser().getFullName());
        assertEquals("Computer Science & Engineering", repeatSync.getUser().getDepartment());
        assertEquals("9876501234", repeatSync.getUser().getPhone());
        assertFalse(Boolean.TRUE.equals(repeatSync.getUser().getProfileCompleted()));
        assertTrue(sentEmails.isEmpty());

        // 3. Rejects missing/invalid phone, password mismatch, and missing/invalid/expired/reused OTP
        CompleteGoogleProfileRequest invalidReq = new CompleteGoogleProfileRequest();
        invalidReq.setFullName("Dr. Maya S.");
        invalidReq.setDepartment("Computer Science & Engineering");
        invalidReq.setDesignation("Associate Professor");
        invalidReq.setPhone("12345");
        invalidReq.setPassword("Faculty@123");
        invalidReq.setConfirmPassword("Faculty@123");
        assertThrows(BadRequestException.class, () -> authService.completeGoogleOnboarding(incompleteUser, invalidReq));

        invalidReq.setPhone("9876501234");
        invalidReq.setConfirmPassword("Different@123");
        assertThrows(BadRequestException.class, () -> authService.completeGoogleOnboarding(incompleteUser, invalidReq));

        // Invalid OTP
        invalidReq.setConfirmPassword("Faculty@123");
        invalidReq.setVerificationCode("000000");
        assertThrows(BadRequestException.class, () -> authService.completeGoogleOnboarding(incompleteUser, invalidReq));

        // Request OTP, then expire it after 121s
        emailVerificationService.sendOnboardingPasswordCode(incompleteUser.getEmail(), incompleteUser.getFullName());
        String expiredOtp = lastPasswordOtp;
        clock.advanceSeconds(121);
        invalidReq.setVerificationCode(expiredOtp);
        assertThrows(BadRequestException.class, () -> authService.completeGoogleOnboarding(incompleteUser, invalidReq));

        // Request fresh OTP, verify it, and complete profile
        emailVerificationService.sendOnboardingPasswordCode(incompleteUser.getEmail(), incompleteUser.getFullName());
        String validOtp = lastPasswordOtp;
        emailVerificationService.verifyOnboardingPasswordCode(incompleteUser.getEmail(), validOtp);
        invalidReq.setVerificationCode(validOtp);

        AuthResponse completed = authService.completeGoogleOnboarding(incompleteUser, invalidReq);
        assertNull(completed.getToken());
        assertTrue(Boolean.TRUE.equals(completed.getUser().getProfileCompleted()));
        assertTrue(Boolean.TRUE.equals(completed.getUser().getPasswordConfigured()));
        assertEquals("PENDING_APPROVAL", completed.getUser().getApprovalStatus());
        assertFalse(Boolean.TRUE.equals(completed.getUser().getIsActive()));

        // Reusing the same OTP must fail
        assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyAndConsumeOnboardingPasswordCode(incompleteUser.getEmail(), validOtp));

        // Admin received exactly 1 email for Google Sign-In, omitting null Faculty ID
        assertEquals(1, notifications.size());
        assertEquals(1, sentEmails.size());
        NotificationEmailPayload adminEmail = sentEmails.get(0);
        assertEquals("New Faculty Registration — Approval Required", adminEmail.title());
        assertEquals("Google Sign-In", adminEmail.registrationMethod());
        assertNull(adminEmail.facultyStaffId());
        assertEquals("http://localhost:5173/admin/faculty", adminEmail.actionUrl());

        // 4. Pending user cannot log in via Google or Password, and UserPrincipal is disabled
        User pendingReloaded = usersById.get(incompleteUser.getId());
        assertFalse(new UserPrincipal(pendingReloaded).isOnboarding());
        assertFalse(new UserPrincipal(pendingReloaded).isEnabled());
        assertThrows(BadRequestException.class,
                () -> authService.syncWithFirebase(new FirebaseSyncRequest("google-token-1")));
        assertThrows(BadRequestException.class,
                () -> authService.login(new LoginRequest("new.google@ksit.edu.in", "Faculty@123")));

        // 5. After admin approval, returning Google user AND password login both succeed without onboarding
        authService.approveFacultyByAdmin(incompleteUser.getId(), adminUser);
        AuthResponse approvedGoogle = authService.syncWithFirebase(new FirebaseSyncRequest("google-token-1"));
        assertNotNull(approvedGoogle.getToken());
        assertTrue(Boolean.TRUE.equals(approvedGoogle.getUser().getProfileCompleted()));

        AuthResponse approvedPassword = authService.login(new LoginRequest("new.google@ksit.edu.in", "Faculty@123"));
        assertNotNull(approvedPassword.getToken());
    }

    @Test
    void rejectedGoogleUser_remainsBlockedAndCannotReenterOnboarding() {
        stubTokens.put("google-token-rej", new FirebaseTokenService.FirebaseUserData(
                "fb-google-rej", "rejected.google@ksit.edu.in", "Dr. Rejected", true, Instant.now()));

        AuthResponse sync = authService.syncWithFirebase(new FirebaseSyncRequest("google-token-rej"));
        User user = usersById.get(sync.getUser().getId());
        authService.rejectFacultyByAdmin(user.getId(), "Outside department", adminUser);

        assertFalse(new UserPrincipal(user).isOnboarding());
        assertFalse(new UserPrincipal(user).isEnabled());
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> authService.syncWithFirebase(new FirebaseSyncRequest("google-token-rej")));
        assertTrue(ex.getMessage().toLowerCase().contains("declined"));
    }
}
