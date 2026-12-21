package com.campus.booking.service;

import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class EmailVerificationService {

    public static final String NAMESPACE = "email";
    public static final String PASSWORD_CHANGE_NAMESPACE = "password-change";
    public static final String ONBOARDING_NAMESPACE = "onboarding";
    public static final String ADMIN_TRANSFER_NAMESPACE = "admin-transfer";
    public static final long CODE_TTL_SECONDS = 120L; // 2 minutes
    public static final long RESEND_COOLDOWN_SECONDS = 60L;
    public static final int MAX_ATTEMPTS = 5;

    private final SecureRandom secureRandom = new SecureRandom();
    private final OtpChallengeStore challengeStore;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final Clock clock;

    @Autowired
    public EmailVerificationService(OtpChallengeStore challengeStore,
                                    UserRepository userRepository,
                                    EmailService emailService) {
        this(challengeStore, userRepository, emailService, Clock.systemUTC());
    }

    public EmailVerificationService(OtpChallengeStore challengeStore,
                                    UserRepository userRepository,
                                    EmailService emailService,
                                    Clock clock) {
        this.challengeStore = challengeStore;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.clock = clock;
    }

    public SendCodeResult sendRegistrationCode(String rawEmail, String fullName) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new BadRequestException("College email is required");
        }
        String cleanEmail = rawEmail.trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new BadRequestException("An account with this email address already exists");
        }

        Instant now = clock.instant();
        OtpChallenge existing = challengeStore.find(NAMESPACE, cleanEmail).orElse(null);
        if (existing != null && now.isBefore(existing.resendAllowedAt())) {
            long waitSec = Math.max(1L, existing.resendAllowedAt().getEpochSecond() - now.getEpochSecond());
            throw new BadRequestException("Please wait " + waitSec + " seconds before requesting another verification code.");
        }

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        byte[] hash = sha256(cleanEmail + ":" + code);
        OtpChallenge next = new OtpChallenge(
                hash,
                now.plusSeconds(CODE_TTL_SECONDS),
                now.plusSeconds(RESEND_COOLDOWN_SECONDS),
                0,
                false
        );
        challengeStore.save(NAMESPACE, cleanEmail, next, Duration.ofSeconds(CODE_TTL_SECONDS));

        boolean smtpConfigured = emailService.isSmtpConfigured();
        boolean mailDelivered = emailService.sendRegistrationVerificationCode(cleanEmail, fullName, code);
        return new SendCodeResult(mailDelivered, CODE_TTL_SECONDS, RESEND_COOLDOWN_SECONDS, smtpConfigured || mailDelivered);
    }

    public SendCodeResult sendPasswordChangeCode(String rawEmail, String fullName) {
        return sendCodeForExistingAccount(PASSWORD_CHANGE_NAMESPACE, rawEmail, fullName, false);
    }

    public SendCodeResult sendOnboardingPasswordCode(String rawEmail, String fullName) {
        return sendCodeForExistingAccount(ONBOARDING_NAMESPACE, rawEmail, fullName, false);
    }

    public SendCodeResult sendAdminTransferCode(String rawEmail, String fullName) {
        return sendCodeForExistingAccount(ADMIN_TRANSFER_NAMESPACE, rawEmail, fullName, true);
    }

    private SendCodeResult sendCodeForExistingAccount(String namespace, String rawEmail, String fullName, boolean adminTransfer) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new BadRequestException("Account email is required");
        }
        String cleanEmail = rawEmail.trim().toLowerCase();

        Instant now = clock.instant();
        OtpChallenge existing = challengeStore.find(namespace, cleanEmail).orElse(null);
        if (existing != null && now.isBefore(existing.resendAllowedAt())) {
            long waitSec = Math.max(1L, existing.resendAllowedAt().getEpochSecond() - now.getEpochSecond());
            throw new BadRequestException("Please wait " + waitSec + " seconds before requesting another verification code.");
        }

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        byte[] hash = sha256(cleanEmail + ":" + code);
        OtpChallenge next = new OtpChallenge(
                hash,
                now.plusSeconds(CODE_TTL_SECONDS),
                now.plusSeconds(RESEND_COOLDOWN_SECONDS),
                0,
                false
        );
        challengeStore.save(namespace, cleanEmail, next, Duration.ofSeconds(CODE_TTL_SECONDS));

        boolean smtpConfigured = emailService.isSmtpConfigured();
        boolean mailDelivered = adminTransfer
                ? emailService.sendAdminTransferVerificationCode(cleanEmail, fullName, code)
                : emailService.sendPasswordChangeVerificationCode(cleanEmail, fullName, code);
        return new SendCodeResult(mailDelivered, CODE_TTL_SECONDS, RESEND_COOLDOWN_SECONDS, smtpConfigured || mailDelivered);
    }

    public void verifyAdminTransferCode(String rawEmail, String rawCode) {
        verifyCodeForNamespace(ADMIN_TRANSFER_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyAndConsumeAdminTransferCode(String rawEmail, String rawCode) {
        verifyAndConsumeForNamespace(ADMIN_TRANSFER_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyPasswordChangeCode(String rawEmail, String rawCode) {
        verifyCodeForNamespace(PASSWORD_CHANGE_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyAndConsumePasswordChangeCode(String rawEmail, String rawCode) {
        verifyAndConsumeForNamespace(PASSWORD_CHANGE_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyOnboardingPasswordCode(String rawEmail, String rawCode) {
        verifyCodeForNamespace(ONBOARDING_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyAndConsumeOnboardingPasswordCode(String rawEmail, String rawCode) {
        verifyAndConsumeForNamespace(ONBOARDING_NAMESPACE, rawEmail, rawCode);
    }

    public void verifyCode(String rawEmail, String rawCode) {
        verifyCodeForNamespace(NAMESPACE, rawEmail, rawCode);
    }

    public void verifyAndConsume(String rawEmail, String rawCode) {
        verifyAndConsumeForNamespace(NAMESPACE, rawEmail, rawCode);
    }

    private void verifyCodeForNamespace(String namespace, String rawEmail, String rawCode) {
        String cleanEmail = rawEmail == null ? "" : rawEmail.trim().toLowerCase();
        OtpChallenge valid = validateChallenge(namespace, cleanEmail, rawCode);
        if (valid.verified()) {
            throw new BadRequestException("Verification code has already been used. Please proceed or request a new code.");
        }
        OtpChallenge marked = new OtpChallenge(
                valid.codeHash(),
                valid.expiresAt(),
                valid.resendAllowedAt(),
                valid.attempts(),
                true
        );
        Duration remainingTtl = Duration.between(clock.instant(), valid.expiresAt());
        if (remainingTtl.isNegative() || remainingTtl.isZero()) {
            challengeStore.delete(namespace, cleanEmail);
            throw new BadRequestException("Verification code has expired. Please request a new code.");
        }
        challengeStore.save(namespace, cleanEmail, marked, remainingTtl);
    }

    private void verifyAndConsumeForNamespace(String namespace, String rawEmail, String rawCode) {
        String cleanEmail = rawEmail == null ? "" : rawEmail.trim().toLowerCase();
        OtpChallenge challenge = challengeStore.find(namespace, cleanEmail).orElse(null);
        if (challenge != null && challenge.verified()) {
            if (clock.instant().isAfter(challenge.expiresAt())) {
                challengeStore.delete(namespace, cleanEmail);
                throw new BadRequestException("Verification code has expired. Please request a new code.");
            }
            challengeStore.delete(namespace, cleanEmail);
            return;
        }
        validateChallenge(namespace, cleanEmail, rawCode);
        challengeStore.delete(namespace, cleanEmail);
    }

    private OtpChallenge validateChallenge(String namespace, String cleanEmail, String rawCode) {
        String cleanCode = rawCode == null ? "" : rawCode.trim();

        if (!cleanCode.matches("^\\d{6}$")) {
            throw new BadRequestException("Please enter the 6-digit verification code sent to your email.");
        }

        OtpChallenge challenge = challengeStore.find(namespace, cleanEmail).orElse(null);
        if (challenge == null) {
            throw new BadRequestException("No active verification code found or code has expired. Please request a verification code first.");
        }

        Instant now = clock.instant();
        if (now.isAfter(challenge.expiresAt())) {
            challengeStore.delete(namespace, cleanEmail);
            throw new BadRequestException("Verification code has expired. Please request a new code.");
        }

        if (challenge.attempts() >= MAX_ATTEMPTS) {
            challengeStore.delete(namespace, cleanEmail);
            throw new BadRequestException("Too many invalid attempts. Please request a new verification code.");
        }

        byte[] candidateHash = sha256(cleanEmail + ":" + cleanCode);
        if (!MessageDigest.isEqual(challenge.codeHash(), candidateHash)) {
            int nextAttempts = challenge.attempts() + 1;
            if (nextAttempts >= MAX_ATTEMPTS) {
                challengeStore.delete(namespace, cleanEmail);
                throw new BadRequestException("Too many invalid attempts. Please request a new verification code.");
            }
            Duration remainingTtl = Duration.between(now, challenge.expiresAt());
            challengeStore.save(
                    namespace,
                    cleanEmail,
                    new OtpChallenge(
                            challenge.codeHash(),
                            challenge.expiresAt(),
                            challenge.resendAllowedAt(),
                            nextAttempts,
                            false
                    ),
                    remainingTtl
            );
            throw new BadRequestException("Invalid verification code. Please check your inbox and try again.");
        }

        return challenge;
    }

    private byte[] sha256(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record SendCodeResult(boolean mailDelivered, long expiresInSeconds, long resendCooldownSeconds, boolean smtpConfigured) {
        public SendCodeResult(boolean mailDelivered, long expiresInSeconds, long resendCooldownSeconds) {
            this(mailDelivered, expiresInSeconds, resendCooldownSeconds, mailDelivered);
        }
    }
}
