package com.campus.booking.service;

import com.campus.booking.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class FirebaseTokenService {

    private static final Logger log = LoggerFactory.getLogger(FirebaseTokenService.class);
    private static final String GOOGLE_CERTS_URL =
            "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

    @Value("${app.firebase.config-file:classpath:firebase-service-account.json}")
    private Resource firebaseConfigFile;

    @Value("${app.firebase.project-id:campus-booking-f8217}")
    private String firebaseProjectId;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, PublicKey> cachedPublicKeys = new ConcurrentHashMap<>();
    private volatile Instant keysExpireAt = Instant.EPOCH;
    private boolean initialized = false;

    @PostConstruct
    public void init() {
        try {
            if (firebaseConfigFile != null && firebaseConfigFile.exists()) {
                try (InputStream is = firebaseConfigFile.getInputStream()) {
                    FirebaseOptions options = FirebaseOptions.builder()
                            .setCredentials(GoogleCredentials.fromStream(is))
                            .build();
                    if (FirebaseApp.getApps().isEmpty()) {
                        FirebaseApp.initializeApp(options);
                    }
                    initialized = true;
                    log.info("Firebase Admin SDK successfully initialized with service account credentials.");
                }
            } else {
                log.info("No Firebase service account JSON file detected at '{}'. Using Google public X.509 certificate verification for project '{}'.",
                        firebaseConfigFile, firebaseProjectId);
            }
        } catch (Exception ex) {
            log.warn("Could not initialize Firebase Admin SDK from credentials: {}. Falling back to Google public X.509 certificate verification.", ex.getMessage());
        }
    }

    public FirebaseUserData verifyToken(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw new BadRequestException("Firebase ID token cannot be empty");
        }

        // 1. If Firebase Admin SDK is initialized, verify via official SDK
        if (initialized) {
            try {
                FirebaseToken token = FirebaseAuth.getInstance().verifyIdToken(idToken);
                String email = token.getEmail();
                String name = token.getName();
                String uid = token.getUid();
                boolean emailVerified = token.isEmailVerified();
                if (uid == null || uid.isBlank()) {
                    throw new BadRequestException("Firebase token does not contain a valid subject");
                }
                if (email == null || email.isBlank()) {
                    throw new BadRequestException("Firebase token does not contain a verified email address");
                }
                if (!emailVerified) {
                    throw new BadRequestException("Firebase account email address is not verified");
                }
                Instant issuedAt = extractIssuedAtFromClaims(token.getClaims());
                return new FirebaseUserData(uid, email, name, true, issuedAt);
            } catch (BadRequestException ex) {
                throw ex;
            } catch (Exception e) {
                log.error("Firebase Admin SDK token verification failed: {}", e.getMessage());
                throw new BadRequestException("Invalid or expired Firebase ID token");
            }
        }

        // 2. Cryptographically verify RS256 signature & claims using Google's official Firebase public X.509 certificates
        return verifyWithGooglePublicKeys(idToken);
    }

    private FirebaseUserData verifyWithGooglePublicKeys(String idToken) {
        try {
            String[] parts = idToken.split("\\.");
            if (parts.length != 3 || parts[2].isBlank()) {
                throw new BadRequestException("Invalid Firebase ID token structure");
            }

            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode header = objectMapper.readTree(new String(headerBytes, StandardCharsets.UTF_8));
            String alg = header.has("alg") ? header.get("alg").asText() : "";
            String kid = header.has("kid") ? header.get("kid").asText() : "";

            if (!"RS256".equals(alg) || kid.isBlank()) {
                throw new BadRequestException("Unsupported or unsigned Firebase ID token");
            }

            PublicKey publicKey = resolvePublicKey(kid);
            if (publicKey == null) {
                throw new BadRequestException("Unable to verify Firebase ID token signing key");
            }

            String expectedIssuer = "https://securetoken.google.com/" + firebaseProjectId;
            Claims claims = Jwts.parser()
                    .verifyWith(publicKey)
                    .requireIssuer(expectedIssuer)
                    .requireAudience(firebaseProjectId)
                    .build()
                    .parseSignedClaims(idToken)
                    .getPayload();

            String uid = claims.getSubject();
            String email = claims.get("email", String.class);
            String name = claims.get("name", String.class);
            Boolean emailVerifiedClaim = claims.get("email_verified", Boolean.class);
            boolean emailVerified = Boolean.TRUE.equals(emailVerifiedClaim);
            Instant issuedAt = claims.getIssuedAt() != null ? claims.getIssuedAt().toInstant() : null;

            if (uid == null || uid.isBlank()) {
                throw new BadRequestException("Firebase token does not contain a valid subject");
            }
            if (email == null || email.isBlank()) {
                throw new BadRequestException("Firebase token does not contain a verified email address");
            }
            if (!emailVerified) {
                throw new BadRequestException("Firebase account email address is not verified");
            }

            return new FirebaseUserData(uid, email, name, true, issuedAt);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Firebase ID token verification failed: {}", ex.getMessage());
            throw new BadRequestException("Invalid or expired Firebase ID token");
        }
    }

    private PublicKey resolvePublicKey(String kid) {
        if (Instant.now().isBefore(keysExpireAt) && cachedPublicKeys.containsKey(kid)) {
            return cachedPublicKeys.get(kid);
        }

        synchronized (this) {
            if (Instant.now().isBefore(keysExpireAt) && cachedPublicKeys.containsKey(kid)) {
                return cachedPublicKeys.get(kid);
            }
            refreshGooglePublicKeys();
            return cachedPublicKeys.get(kid);
        }
    }

    private void refreshGooglePublicKeys() {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(GOOGLE_CERTS_URL).toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);

            int status = conn.getResponseCode();
            if (status != 200) {
                throw new BadRequestException("Unable to fetch Google public certificates for token verification");
            }

            String responseBody;
            try (InputStream is = conn.getInputStream()) {
                responseBody = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }

            JsonNode root = objectMapper.readTree(responseBody);
            CertificateFactory certFactory = CertificateFactory.getInstance("X.509");
            Map<String, PublicKey> freshKeys = new ConcurrentHashMap<>();

            Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                byte[] certBytes = entry.getValue().asText().getBytes(StandardCharsets.UTF_8);
                try (InputStream certStream = new ByteArrayInputStream(certBytes)) {
                    X509Certificate cert = (X509Certificate) certFactory.generateCertificate(certStream);
                    freshKeys.put(entry.getKey(), cert.getPublicKey());
                }
            }

            cachedPublicKeys.clear();
            cachedPublicKeys.putAll(freshKeys);

            String cacheControl = conn.getHeaderField("Cache-Control");
            long maxAgeSeconds = parseMaxAge(cacheControl != null ? cacheControl : "");
            keysExpireAt = Instant.now().plusSeconds(maxAgeSeconds > 0 ? maxAgeSeconds : 3600);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to fetch Google Firebase public keys: {}", ex.getMessage());
            throw new BadRequestException("Unable to verify Firebase ID token at this time");
        }
    }

    private long parseMaxAge(String cacheControl) {
        for (String directive : cacheControl.split(",")) {
            String trimmed = directive.trim().toLowerCase();
            if (trimmed.startsWith("max-age=")) {
                try {
                    return Long.parseLong(trimmed.substring("max-age=".length()));
                } catch (NumberFormatException ignored) {
                    return 3600;
                }
            }
        }
        return 3600;
    }

    private Instant extractIssuedAtFromClaims(Map<String, Object> claims) {
        if (claims == null) return null;
        Object iat = claims.get("iat");
        if (iat instanceof Number num) {
            return Instant.ofEpochSecond(num.longValue());
        }
        return null;
    }

    public static class FirebaseUserData {
        private final String uid;
        private final String email;
        private final String name;
        private final boolean emailVerified;
        private final Instant issuedAt;

        public FirebaseUserData(String uid, String email, String name) {
            this(uid, email, name, true, null);
        }

        public FirebaseUserData(String uid, String email, String name, Instant issuedAt) {
            this(uid, email, name, true, issuedAt);
        }

        public FirebaseUserData(String uid, String email, String name, boolean emailVerified, Instant issuedAt) {
            this.uid = uid;
            this.email = email;
            this.name = name;
            this.emailVerified = emailVerified;
            this.issuedAt = issuedAt;
        }

        public String getUid() {
            return uid;
        }

        public String getEmail() {
            return email;
        }

        public String getName() {
            return name;
        }

        public boolean isEmailVerified() {
            return emailVerified;
        }

        public Instant getIssuedAt() {
            return issuedAt;
        }
    }
}
