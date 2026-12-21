package com.campus.booking;

import com.campus.booking.dto.RegisterRequest;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.registration.verification.enabled=false")
@Transactional
public class Phase1SecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FirebaseTokenService firebaseTokenService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtService jwtService;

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

    private User activeFaculty;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        departmentCellRepository.deleteAll();
        userRepository.deleteAll();

        activeFaculty = userRepository.save(new User(
                "faculty.sec@campus.edu",
                passwordEncoder.encode("Password@123"),
                "Security Test Faculty",
                "FAC-SEC-01",
                "Computer Science",
                "Professor",
                "9876543210",
                "ROLE_FACULTY"
        ));
    }

    @Test
    @DisplayName("Rejects forged unsigned Firebase JWT")
    void testRejectsForgedUnsignedFirebaseJwt() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"email\":\"admin@campus.edu\",\"sub\":\"fake-uid\"}".getBytes(StandardCharsets.UTF_8));
        String forgedToken = header + "." + payload + ".";

        assertThrows(BadRequestException.class, () -> firebaseTokenService.verifyToken(forgedToken));
    }

    @Test
    @DisplayName("Rejects valid JWT when user account is deactivated")
    void testRejectsJwtForDeactivatedUser() throws Exception {
        String token = jwtService.generateToken(new UserPrincipal(activeFaculty));

        // Active user succeeds
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Deactivate user
        activeFaculty.setIsActive(false);
        userRepository.save(activeFaculty);

        // Same JWT must now be rejected
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Requires authentication for POST departments and designations while keeping GET public")
    void testDepartmentAndDesignationAccessControl() throws Exception {
        // Public GET remains accessible
        mockMvc.perform(get("/api/departments")).andExpect(status().isOk());
        mockMvc.perform(get("/api/designations")).andExpect(status().isOk());

        // Unauthenticated POST is rejected
        mockMvc.perform(post("/api/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rogue Dept\",\"type\":\"DEPARTMENT\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/designations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Rogue Title\"}"))
                .andExpect(status().isUnauthorized());

        // Authenticated POST succeeds
        String token = jwtService.generateToken(new UserPrincipal(activeFaculty));
        mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Authenticated Dept\",\"type\":\"DEPARTMENT\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("bootstrapInitialAdmin succeeds when staffId is null")
    void testBootstrapAdminWithNullStaffId() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("rootadmin@campus.edu");
        req.setPassword("Admin@1234");
        req.setFullName("Root Admin");
        req.setStaffId(null);
        req.setPhone("9876543210");

        var res = authService.bootstrapInitialAdmin(req);
        assertNotNull(res);
        assertNotNull(res.getToken());
        assertEquals("ROLE_ADMIN", res.getUser().getRole());
        assertNull(res.getUser().getStaffId());
    }

    @Test
    @DisplayName("Tokens issued before a backend restart are rejected on the new server boot")
    void testTokensInvalidatedAcrossBackendRestart() throws Exception {
        UserPrincipal principal = new UserPrincipal(activeFaculty);
        com.campus.booking.security.JwtService previousBootJwtService =
                new com.campus.booking.security.JwtService(
                        "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                        86400000L
                );

        String preRestartToken = previousBootJwtService.generateToken(principal);
        assertTrue(previousBootJwtService.validateToken(preRestartToken, principal));
        // Current Spring Boot context has a different bootInstanceId, so pre-restart JWT fails
        assertFalse(jwtService.validateToken(preRestartToken, principal));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/auth/profile")
                        .header("Authorization", "Bearer " + preRestartToken))
                .andExpect(status().isUnauthorized());

        String currentBootToken = jwtService.generateToken(principal);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/auth/profile")
                        .header("Authorization", "Bearer " + currentBootToken))
                .andExpect(status().isOk());
    }
}
