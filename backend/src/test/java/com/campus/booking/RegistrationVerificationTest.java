package com.campus.booking;

import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("null")
public class RegistrationVerificationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private BookingRepository bookingRepository;

    @MockitoBean
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        when(emailService.sendRegistrationVerificationCode(anyString(), anyString(), anyString())).thenReturn(true);
    }

    @Test
    @DisplayName("Faculty registration enforces 6-digit email OTP, rejects invalid/replayed codes, and enforces resend cooldown")
    void registrationRequiresValidSingleUseOtp() throws Exception {
        String email = "otp-faculty@campus.edu";

        // 1. Registering without requesting a code fails
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Faculty@123\",\"fullName\":\"OTP Faculty\"}"))
                .andExpect(status().isBadRequest());

        // 2. Request 6-digit verification code
        mockMvc.perform(post("/api/auth/send-registration-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"fullName\":\"OTP Faculty\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mailDelivered").value(true));

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendRegistrationVerificationCode(eq(email), eq("OTP Faculty"), codeCaptor.capture());
        String issuedCode = codeCaptor.getValue();
        assertTrue(issuedCode.matches("^\\d{6}$"));

        // 3. Immediate resend within 60s cooldown is rejected
        mockMvc.perform(post("/api/auth/send-registration-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"fullName\":\"OTP Faculty\"}"))
                .andExpect(status().isBadRequest());

        // 4. Wrong 6-digit code fails
        String wrongCode = issuedCode.equals("000000") ? "111111" : "000000";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Faculty@123\",\"fullName\":\"OTP Faculty\",\"phone\":\"9876543210\",\"verificationCode\":\"" + wrongCode + "\"}"))
                .andExpect(status().isBadRequest());

        // 5. Valid 6-digit code succeeds
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Faculty@123\",\"fullName\":\"OTP Faculty\",\"phone\":\"9876543210\",\"verificationCode\":\"" + issuedCode + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        // 6. Reusing the same code fails (single-use + email already exists)
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"other@campus.edu\",\"password\":\"Faculty@123\",\"fullName\":\"Other\",\"phone\":\"9876543210\",\"verificationCode\":\"" + issuedCode + "\"}"))
                .andExpect(status().isBadRequest());
    }
}
