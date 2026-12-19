package com.campus.booking;

import com.campus.booking.entity.User;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.registration.verification.enabled=false",
        "app.faculty.approval.required=false"
})
@Transactional
@SuppressWarnings("null")
public class PasswordPolicyTest {

    @Autowired
    private MockMvc mockMvc;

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

    @Autowired
    private JwtService jwtService;

    private User legacyUser;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueRepository.deleteAll();
        departmentCellRepository.deleteAll();
        userRepository.deleteAll();

        // Pre-existing user with a legacy password that does not meet the new complexity rules
        legacyUser = userRepository.save(new User(
                "legacy.user@campus.edu",
                passwordEncoder.encode("legacy1"),
                "Legacy Faculty",
                "FAC-LEG-01",
                "Computer Science",
                "Professor",
                "9876543210",
                "ROLE_FACULTY"
        ));
    }

    @Test
    @DisplayName("Rejects registration passwords failing length, uppercase, lowercase, or digit rules")
    void testRegisterRejectsInvalidPasswords() throws Exception {
        String[] invalidPasswords = {
                "Ab12345",     // < 8 chars
                "abcdef12",    // missing uppercase
                "ABCDEF12",    // missing lowercase
                "Abcdefgh"     // missing number
        };

        for (int i = 0; i < invalidPasswords.length; i++) {
            String body = String.format(
                    "{\"email\":\"bad%d@campus.edu\",\"password\":\"%s\",\"fullName\":\"Bad User %d\"}",
                    i, invalidPasswords[i], i
            );
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false));
        }
    }

    @Test
    @DisplayName("Accepts registration password meeting policy with or without special characters")
    void testRegisterAcceptsValidPasswords() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"valid1@campus.edu\",\"password\":\"Abcdef12\",\"fullName\":\"Valid One\",\"phone\":\"9876543210\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"valid2@campus.edu\",\"password\":\"Abcdef12!@#\",\"fullName\":\"Valid Two\",\"phone\":\"9876543211\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    @DisplayName("Change-password rejects weak new passwords and accepts compliant new password")
    void testChangePasswordPolicy() throws Exception {
        String token = jwtService.generateToken(new UserPrincipal(legacyUser));

        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"legacy1\",\"newPassword\":\"weakpw\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"legacy1\",\"newPassword\":\"StrongPass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Existing user with legacy password can still log in")
    void testLegacyUserCanStillLogin() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"legacy.user@campus.edu\",\"password\":\"legacy1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }
}
