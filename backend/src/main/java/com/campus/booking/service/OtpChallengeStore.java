package com.campus.booking.service;

import java.time.Duration;
import java.util.Optional;

/**
 * Storage abstraction for OTP verification challenges.
 * Allows swapping the in-memory implementation for Redis later without modifying verification services.
 */
public interface OtpChallengeStore {

    Optional<OtpChallenge> find(String namespace, String key);

    void save(String namespace, String key, OtpChallenge challenge, Duration ttl);

    void delete(String namespace, String key);
}
