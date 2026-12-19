package com.campus.booking.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory implementation of {@link OtpChallengeStore}.
 * Uses namespaced keys so independent channels (e.g., email vs. phone) never collide,
 * and evicts expired entries on access and periodic writes.
 */
@Component
public class InMemoryOtpChallengeStore implements OtpChallengeStore {

    private final Map<String, OtpChallenge> store = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public InMemoryOtpChallengeStore() {
        this(Clock.systemUTC());
    }

    public InMemoryOtpChallengeStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Optional<OtpChallenge> find(String namespace, String key) {
        String compositeKey = buildKey(namespace, key);
        OtpChallenge challenge = store.get(compositeKey);
        if (challenge == null) {
            return Optional.empty();
        }
        if (clock.instant().isAfter(challenge.expiresAt())) {
            store.remove(compositeKey, challenge);
            return Optional.empty();
        }
        return Optional.of(challenge);
    }

    @Override
    public void save(String namespace, String key, OtpChallenge challenge, Duration ttl) {
        purgeExpired();
        store.put(buildKey(namespace, key), challenge);
    }

    @Override
    public void delete(String namespace, String key) {
        store.remove(buildKey(namespace, key));
    }

    public void purgeExpired() {
        Instant now = clock.instant();
        store.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
    }

    public int size() {
        purgeExpired();
        return store.size();
    }

    private String buildKey(String namespace, String key) {
        return namespace + ":" + key;
    }
}
