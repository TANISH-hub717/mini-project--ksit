package com.campus.booking;

import com.campus.booking.dto.FirebasePasswordSyncRequest;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@SuppressWarnings("null")
public class Phase2PasswordSyncTest {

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

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        departmentCellRepository.deleteAll();
        userRepository.deleteAll();

        facultyUser = userRepository.save(new User(
                "reset.faculty@campus.edu",
                passwordEncoder.encode("OldPassword@123"),
                "Reset Test Faculty",
                "FAC-RST-01",
                "Computer Science",
                "Professor",
                "9876543210",
                "ROLE_FACULTY"
        ));
    }

    @Test
    @DisplayName("Synchronizes backend password hash when Firebase token is recent and valid")
    void testSyncPasswordWithRecentFirebaseToken() {
        when(firebaseTokenService.verifyToken("valid-recent-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", Instant.now()));

        FirebasePasswordSyncRequest req = new FirebasePasswordSyncRequest();
        req.setIdToken("valid-recent-token");
        req.setNewPassword("NewPassword@456");

        var res = authService.syncPasswordWithFirebase(req);
        assertNotNull(res);
        assertNotNull(res.getToken());
        assertEquals("reset.faculty@campus.edu", res.getUser().getEmail());

        // Subsequent normal login with new password must succeed
        var loginRes = authService.login(new LoginRequest("reset.faculty@campus.edu", "NewPassword@456"));
        assertNotNull(loginRes.getToken());
    }

    @Test
    @DisplayName("Rejects stale Firebase token older than 5 minutes for password synchronization")
    void testRejectsStaleFirebaseTokenForPasswordSync() {
        when(firebaseTokenService.verifyToken("stale-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", Instant.now().minusSeconds(600)));

        FirebasePasswordSyncRequest req = new FirebasePasswordSyncRequest();
        req.setIdToken("stale-token");
        req.setNewPassword("NewPassword@456");

        assertThrows(BadRequestException.class, () -> authService.syncPasswordWithFirebase(req));
    }

    @Test
    @DisplayName("Rejects password synchronization for deactivated user")
    void testRejectsPasswordSyncForDeactivatedUser() {
        facultyUser.setIsActive(false);
        userRepository.save(facultyUser);

        when(firebaseTokenService.verifyToken("valid-recent-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-1", "reset.faculty@campus.edu", "Reset Test Faculty", Instant.now()));

        FirebasePasswordSyncRequest req = new FirebasePasswordSyncRequest();
        req.setIdToken("valid-recent-token");
        req.setNewPassword("NewPassword@456");

        assertThrows(BadRequestException.class, () -> authService.syncPasswordWithFirebase(req));
    }

    @Test
    @DisplayName("Returns generic error without leaking existence when email is not registered")
    void testRejectsUnknownEmailWithGenericError() {
        when(firebaseTokenService.verifyToken("unknown-user-token"))
                .thenReturn(new FirebaseTokenService.FirebaseUserData(
                        "fb-uid-99", "nobody@campus.edu", "Nobody", Instant.now()));

        FirebasePasswordSyncRequest req = new FirebasePasswordSyncRequest();
        req.setIdToken("unknown-user-token");
        req.setNewPassword("NewPassword@456");

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> authService.syncPasswordWithFirebase(req));
        assertEquals("Invalid email or password", ex.getMessage());
    }
}
