package com.campus.booking.service;

import java.time.Instant;

/**
 * Immutable representation of an active OTP verification challenge.
 * Designed to be storage-agnostic so in-memory or Redis stores can serialize/store it identically.
 */
public record OtpChallenge(
        byte[] codeHash,
        Instant expiresAt,
        Instant resendAllowedAt,
        int attempts,
        boolean verified
) {
}
