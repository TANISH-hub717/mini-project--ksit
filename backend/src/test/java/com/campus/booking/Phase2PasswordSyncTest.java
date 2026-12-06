package com.campus.booking;

import com.campus.booking.dto.FirebaseSyncRequest;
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
    private String originalHash;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        departmentCellRepository.deleteAll();
        userRepository.deleteAll();

        originalHash = passwordEncoder.encode("OldPassword@123");
        facultyUser = userRepository.save(new User(
                "reset.faculty@campus.edu",
                originalHash,
                "Reset Test Faculty",
                "FAC-RST-01",
                "Computer Science",
                "Professor",
                "9876543210",
                "ROLE_FACULTY"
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
        assertEquals(originalHash, reloaded.getPasswordHash());
    }

    @Test
    @DisplayName("Verified Firebase sign-in binds firebaseUid and issues backend JWT without overwriting passwordHash")
    void testVerifiedFirebaseSyncBindsUidAndDoesNotOverwritePasswordHash() throws Exception {
        when(firebaseTokenService.verifyToken("valid-fb-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", true, Instant.now()));

        var res = authService.syncWithFirebase(new FirebaseSyncRequest("valid-fb-token"));
        assertNotNull(res.getToken());

        User updated = userRepository.findById(facultyUser.getId()).orElseThrow();
        assertEquals("fb-uid-1", updated.getFirebaseUid());
        assertEquals(originalHash, updated.getPasswordHash());

        // Issued JWT works against protected endpoint
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + res.getToken()))
                .andExpect(status().isOk());

        // Existing local login remains functional
        var loginRes = authService.login(new LoginRequest("reset.faculty@campus.edu", "OldPassword@123"));
        assertNotNull(loginRes.getToken());
    }

    @Test
    @DisplayName("Rejects Firebase UID mismatch for an already-bound account")
    void testRejectsFirebaseUidMismatch() {
        facultyUser.setFirebaseUid("fb-uid-legit");
        userRepository.save(facultyUser);

        when(firebaseTokenService.verifyToken("mismatched-uid-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-attacker", "reset.faculty@campus.edu", "Attacker", true, Instant.now()));

        assertThrows(BadRequestException.class,
                () -> authService.syncWithFirebase(new FirebaseSyncRequest("mismatched-uid-token")));
    }

    @Test
    @DisplayName("Rejects Firebase sign-in when email is not verified")
    void testRejectsUnverifiedFirebaseEmail() {
        when(firebaseTokenService.verifyToken("unverified-email-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-unverified", "reset.faculty@campus.edu", "Unverified", false, Instant.now()));

        assertThrows(BadRequestException.class,
                () -> authService.syncWithFirebase(new FirebaseSyncRequest("unverified-email-token")));
    }

    @Test
    @DisplayName("Rejects Firebase sign-in for deactivated user")
    void testRejectsInactiveUserOnFirebaseSync() {
        facultyUser.setIsActive(false);
        userRepository.save(facultyUser);

        when(firebaseTokenService.verifyToken("valid-fb-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", true, Instant.now()));

        assertThrows(BadRequestException.class,
                () -> authService.syncWithFirebase(new FirebaseSyncRequest("valid-fb-token")));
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
