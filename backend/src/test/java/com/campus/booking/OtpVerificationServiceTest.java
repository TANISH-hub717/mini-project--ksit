package com.campus.booking;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.Booking;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.service.EmailService;
import com.campus.booking.service.EmailVerificationService;
import com.campus.booking.service.InMemoryOtpChallengeStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OtpVerificationServiceTest {

    private MutableClock clock;
    private InMemoryOtpChallengeStore store;
    private AtomicReference<String> lastEmailOtp;
    private EmailVerificationService emailVerificationService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-16T18:00:00Z"));
        store = new InMemoryOtpChallengeStore(clock);
        lastEmailOtp = new AtomicReference<>();

        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("existsByEmailIgnoreCase".equals(method.getName())) {
                        return false;
                    }
                    throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );

        EmailService emailService = new EmailService() {
            @Override
            public void sendNewBookingNotificationToReceptionist(Booking booking) {}

            @Override
            public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {}

            @Override
            public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) {
                lastEmailOtp.set(code);
                return true;
            }

            @Override
            public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) {
                lastEmailOtp.set(code);
                return true;
            }

            @Override
            public void sendPortalNotificationEmail(NotificationEmailPayload payload) {}
        };

        emailVerificationService = new EmailVerificationService(store, userRepository, emailService, clock);
    }

    private String captureEmailOtp(String email, String fullName) {
        emailVerificationService.sendRegistrationCode(email, fullName);
        return lastEmailOtp.get();
    }

    @Test
    void emailOtp_verifyAndConsume_isSingleUseAndRemovesRecord() {
        String otp = captureEmailOtp("faculty@ksit.edu.in", "Prof. Test");

        // Inline validation succeeds once
        emailVerificationService.verifyCode("faculty@ksit.edu.in", otp);

        // Re-verifying the same OTP via inline verify is rejected (single-use)
        BadRequestException replayEx = assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyCode("faculty@ksit.edu.in", otp));
        assertTrue(replayEx.getMessage().contains("already been used"));

        // Final registration consumes and deletes the record
        emailVerificationService.verifyAndConsume("faculty@ksit.edu.in", otp);
        assertTrue(store.find(EmailVerificationService.NAMESPACE, "faculty@ksit.edu.in").isEmpty());

        // Attempting to consume again fails
        assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyAndConsume("faculty@ksit.edu.in", otp));
    }

    @Test
    void emailOtp_expiresAfter2MinutesAndRemovesRecord() {
        String otp = captureEmailOtp("expiry@ksit.edu.in", "Prof. Expiry");

        // Still valid at 1m 59s
        clock.advance(Duration.ofMinutes(1).plusSeconds(59));
        assertTrue(store.find(EmailVerificationService.NAMESPACE, "expiry@ksit.edu.in").isPresent());

        // Expired after 2m (at 2m 01s)
        clock.advance(Duration.ofSeconds(2));
        assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyCode("expiry@ksit.edu.in", otp));

        // Record is evicted from store
        assertTrue(store.find(EmailVerificationService.NAMESPACE, "expiry@ksit.edu.in").isEmpty());
        assertEquals(0, store.size());
    }

    @Test
    void emailOtp_enforcesResendCooldownAndInvalidatesPreviousCode() {
        String firstOtp = captureEmailOtp("resend@ksit.edu.in", "Prof. Resend");

        // Immediate resend within 60s is rejected
        clock.advance(Duration.ofSeconds(30));
        BadRequestException cooldownEx = assertThrows(BadRequestException.class,
                () -> emailVerificationService.sendRegistrationCode("resend@ksit.edu.in", "Prof. Resend"));
        assertTrue(cooldownEx.getMessage().contains("wait"));

        // After 60s, resend succeeds and issues a new OTP
        clock.advance(Duration.ofSeconds(31));
        String secondOtp = captureEmailOtp("resend@ksit.edu.in", "Prof. Resend");

        if (!firstOtp.equals(secondOtp)) {
            assertThrows(BadRequestException.class,
                    () -> emailVerificationService.verifyCode("resend@ksit.edu.in", firstOtp));
        }
        emailVerificationService.verifyCode("resend@ksit.edu.in", secondOtp);
        emailVerificationService.verifyAndConsume("resend@ksit.edu.in", secondOtp);
    }

    @Test
    void emailOtp_locksOutAndDeletesAfterFiveInvalidAttempts() {
        String otp = captureEmailOtp("attempts@ksit.edu.in", "Prof. Attempts");
        String wrongOtp = otp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 4; i++) {
            assertThrows(BadRequestException.class,
                    () -> emailVerificationService.verifyCode("attempts@ksit.edu.in", wrongOtp));
            assertTrue(store.find(EmailVerificationService.NAMESPACE, "attempts@ksit.edu.in").isPresent());
        }

        // 5th invalid attempt removes the challenge
        BadRequestException lockoutEx = assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyCode("attempts@ksit.edu.in", wrongOtp));
        assertTrue(lockoutEx.getMessage().contains("Too many invalid attempts"));
        assertTrue(store.find(EmailVerificationService.NAMESPACE, "attempts@ksit.edu.in").isEmpty());

        // Even the originally valid OTP no longer works
        assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyCode("attempts@ksit.edu.in", otp));
    }

    @Test
    void restartBehaviour_newInMemoryStoreClearsPendingOtps() {
        String emailOtp = captureEmailOtp("restart@ksit.edu.in", "Prof. Restart");

        // Simulate JVM restart with a fresh InMemoryOtpChallengeStore
        InMemoryOtpChallengeStore restartedStore = new InMemoryOtpChallengeStore(clock);
        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> false
        );
        EmailService emailService = new EmailService() {
            @Override
            public void sendNewBookingNotificationToReceptionist(Booking booking) {}
            @Override
            public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {}
            @Override
            public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) {
                return true;
            }

            @Override
            public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) {
                return true;
            }

            @Override
            public void sendPortalNotificationEmail(NotificationEmailPayload payload) {}
        };
        EmailVerificationService restartedEmailService =
                new EmailVerificationService(restartedStore, userRepository, emailService, clock);

        assertThrows(BadRequestException.class,
                () -> restartedEmailService.verifyCode("restart@ksit.edu.in", emailOtp));
    }

    @Test
    void passwordChangeOtp_isSingleUseAndIndependentFromRegistrationOtp() {
        emailVerificationService.sendPasswordChangeCode("admin@ksit.edu.in", "Campus Admin");
        String pwdOtp = lastEmailOtp.get();

        // Single-use inline verification + consume
        emailVerificationService.verifyPasswordChangeCode("admin@ksit.edu.in", pwdOtp);
        assertThrows(BadRequestException.class,
                () -> emailVerificationService.verifyPasswordChangeCode("admin@ksit.edu.in", pwdOtp));

        emailVerificationService.verifyAndConsumePasswordChangeCode("admin@ksit.edu.in", pwdOtp);
        assertTrue(store.find(EmailVerificationService.PASSWORD_CHANGE_NAMESPACE, "admin@ksit.edu.in").isEmpty());
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(t -> t.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
