package com.campus.booking;

import com.campus.booking.dto.LoginRequest;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.service.AuthService;
import com.campus.booking.service.FirebaseTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@SuppressWarnings("null")
public class Phase2PasswordSyncTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private DepartmentCellRepository departmentCellRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private FirebaseTokenService firebaseTokenService;

    private User facultyUser;
    private User adminUser;
    private String facultyOriginalHash;
    private String adminOriginalHash;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        departmentCellRepository.deleteAll();
        userRepository.deleteAll();

        facultyOriginalHash = passwordEncoder.encode("OldPassword@123");
        facultyUser = userRepository.save(new User(
                "reset.faculty@campus.edu",
                facultyOriginalHash,
                "Reset Test Faculty",
                "FAC-RST-01",
                "Computer Science",
                "Professor",
                "9876543210",
                "ROLE_FACULTY"
        ));

        adminOriginalHash = passwordEncoder.encode("AdminPass@123");
        adminUser = userRepository.save(new User(
                "admin.sec@campus.edu",
                adminOriginalHash,
                "Security Admin",
                "ADM-SEC-01",
                "Administration",
                "System Administrator",
                "9876543299",
                "ROLE_ADMIN"
        ));
    }

    @Test
    @DisplayName("Unsafe firebase-password-sync endpoint is removed and cannot overwrite password_hash")
    void testPasswordHashOverwriteEndpointRemoved() throws Exception {
        mockMvc.perform(post("/api/auth/firebase-password-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"any-token\",\"newPassword\":\"Hijacked@123\"}"))
                .andExpect(status().is4xxClientError());

        User reloaded = userRepository.findById(facultyUser.getId()).orElseThrow();
        assertEquals(facultyOriginalHash, reloaded.getPasswordHash());
    }

    @Test
    @DisplayName("Unbound ROLE_ADMIN account cannot be auto-linked via Firebase email matching")
    void testUnboundAdminCannotBeAutoLinkedViaFirebaseEmail() throws Exception {
        when(firebaseTokenService.verifyToken("admin-email-claim-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-untrusted", "admin.sec@campus.edu", "Untrusted Caller", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"admin-email-claim-token\"}"))
                .andExpect(status().isBadRequest());

        User reloadedAdmin = userRepository.findById(adminUser.getId()).orElseThrow();
        assertNull(reloadedAdmin.getFirebaseUid());
        assertEquals("ROLE_ADMIN", reloadedAdmin.getRole());
        assertEquals("admin.sec@campus.edu", reloadedAdmin.getEmail());
        assertEquals(adminOriginalHash, reloadedAdmin.getPasswordHash());
    }

    @Test
    @DisplayName("Explicitly bound ROLE_ADMIN account can authenticate with matching Firebase UID")
    void testBoundAdminCanAuthenticateWithMatchingFirebaseUid() throws Exception {
        adminUser.setFirebaseUid("fb-uid-bound-admin");
        userRepository.save(adminUser);

        when(firebaseTokenService.verifyToken("bound-admin-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-bound-admin", "admin.sec@campus.edu", "Security Admin", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"bound-admin-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("ROLE_ADMIN"));
    }

    @Test
    @DisplayName("Inactive ROLE_ADMIN cannot authenticate even when Firebase UID is bound")
    void testInactiveAdminCannotAuthenticateViaFirebase() throws Exception {
        adminUser.setFirebaseUid("fb-uid-bound-admin");
        adminUser.setIsActive(false);
        userRepository.save(adminUser);

        when(firebaseTokenService.verifyToken("inactive-admin-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-bound-admin", "admin.sec@campus.edu", "Security Admin", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"inactive-admin-token\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Verified Firebase sign-in binds non-admin firebaseUid and preserves passwordHash")
    void testVerifiedFirebaseSyncBindsUidAndDoesNotOverwritePasswordHash() throws Exception {
        when(firebaseTokenService.verifyToken("valid-fb-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"valid-fb-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        User updated = userRepository.findById(facultyUser.getId()).orElseThrow();
        assertEquals("fb-uid-1", updated.getFirebaseUid());
        assertEquals(facultyOriginalHash, updated.getPasswordHash());

        var loginRes = authService.login(new LoginRequest("reset.faculty@campus.edu", "OldPassword@123"));
        assertNotNull(loginRes.getToken());

        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + loginRes.getToken()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rejects Firebase UID mismatch and leaves account state unmodified")
    void testRejectsFirebaseUidMismatch() throws Exception {
        facultyUser.setFirebaseUid("fb-uid-legit");
        userRepository.save(facultyUser);

        when(firebaseTokenService.verifyToken("mismatched-uid-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-attacker", "reset.faculty@campus.edu", "Attacker", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"mismatched-uid-token\"}"))
                .andExpect(status().isBadRequest());

        User reloaded = userRepository.findById(facultyUser.getId()).orElseThrow();
        assertEquals("fb-uid-legit", reloaded.getFirebaseUid());
        assertEquals("ROLE_FACULTY", reloaded.getRole());
        assertEquals("reset.faculty@campus.edu", reloaded.getEmail());
        assertEquals(facultyOriginalHash, reloaded.getPasswordHash());
    }

    @Test
    @DisplayName("Rejects Firebase sign-in when email is not verified")
    void testRejectsUnverifiedFirebaseEmail() throws Exception {
        when(firebaseTokenService.verifyToken("unverified-email-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-unverified", "reset.faculty@campus.edu", "Unverified", false, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"unverified-email-token\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Soft-deleted account retains firebase_uid and blocks recreation/login")
    void testSoftDeletedAccountRetainsFirebaseUidAndRemainsBlocked() throws Exception {
        facultyUser.setFirebaseUid("fb-uid-deleted");
        userRepository.save(facultyUser);
        long countBefore = userRepository.count();

        authService.deleteAccount(facultyUser);

        when(firebaseTokenService.verifyToken("deleted-user-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-deleted", "reset.faculty@campus.edu", "Reset Test Faculty", true, Instant.now()));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"deleted-user-token\"}"))
                .andExpect(status().isBadRequest());

        assertEquals(countBefore, userRepository.count());
        User deleted = userRepository.findById(facultyUser.getId()).orElseThrow();
        assertFalse(deleted.getIsActive());
        assertEquals("fb-uid-deleted", deleted.getFirebaseUid());
    }

    @Test
    @DisplayName("Rejects invalid or expired token via MockMvc /api/auth/firebase-sync")
    void testRejectsInvalidTokenAtHttpBoundary() throws Exception {
        when(firebaseTokenService.verifyToken("expired-or-bad-token"))
                .thenThrow(new BadRequestException("Invalid or expired Firebase ID token"));

        mockMvc.perform(post("/api/auth/firebase-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"expired-or-bad-token\"}"))
                .andExpect(status().isBadRequest());
    }
}
