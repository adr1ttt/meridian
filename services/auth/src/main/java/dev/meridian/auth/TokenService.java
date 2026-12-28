package dev.meridian.auth;

import dev.meridian.common.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TokenService {

    // Two tabs can refresh with the same token at once. That is not theft.
    private static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    record Tokens(String accessToken, String refreshToken, long expiresIn) {
    }

    private record StoredToken(UUID family, UUID userId, Instant expiresAt, Instant usedAt, boolean revoked) {
    }

    private final JdbcClient jdbc;
    private final JwtEncoder encoder;
    private final UserRepository users;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();

    TokenService(JdbcClient jdbc, JwtEncoder encoder, UserRepository users, AuthProperties properties) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.users = users;
        this.properties = properties;
    }

    Tokens issue(User user) {
        return issue(user, UUID.randomUUID());
    }

    private Tokens issue(User user, UUID family) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("meridian")
                .subject(user.id().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim("email", user.email())
                .claim("name", user.name())
                .claim("roles", List.of(user.role()))
                .build();
        String accessToken = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.sql("""
                        INSERT INTO refresh_tokens (token_hash, family, user_id, expires_at)
                        VALUES (:hash, :family, :userId, :expiresAt)
                        """)
                .param("hash", hash(refreshToken))
                .param("family", family)
                .param("userId", user.id())
                .param("expiresAt", Timestamp.from(now.plus(properties.refreshTokenTtl())))
                .update();
        return new Tokens(accessToken, refreshToken, properties.accessTokenTtl().toSeconds());
    }

    // noRollbackFor: the family has to stay revoked even though the caller gets an error.
    @Transactional(noRollbackFor = ApiException.class)
    Tokens refresh(String refreshToken) {
        String hash = hash(refreshToken);
        // Signing out and refreshing at the same moment must not leave a fresh token behind.
        familyOf(hash).ifPresent(this::lockFamily);
        StoredToken stored = jdbc.sql("""
                        SELECT family, user_id, expires_at, used_at, revoked
                        FROM refresh_tokens WHERE token_hash = :hash
                        """)
                .param("hash", hash).query(StoredToken.class).optional()
                .orElseThrow(TokenService::invalid);
        Instant now = Instant.now();
        if (stored.revoked() || stored.expiresAt().isBefore(now)) {
            throw invalid();
        }
        if (stored.usedAt() != null && stored.usedAt().plus(REUSE_GRACE).isBefore(now)) {
            revokeFamily(stored.family());
            throw invalid();
        }
        jdbc.sql("UPDATE refresh_tokens SET used_at = coalesce(used_at, now()) WHERE token_hash = :hash")
                .param("hash", hash).update();
        User user = users.findById(stored.userId()).orElseThrow(TokenService::invalid);
        return issue(user, stored.family());
    }

    @Transactional
    void revoke(String refreshToken) {
        familyOf(hash(refreshToken)).ifPresent(family -> {
            lockFamily(family);
            revokeFamily(family);
        });
    }

    private Optional<UUID> familyOf(String hash) {
        return jdbc.sql("SELECT family FROM refresh_tokens WHERE token_hash = :hash")
                .param("hash", hash).query(UUID.class).optional();
    }

    private void lockFamily(UUID family) {
        jdbc.sql("SELECT pg_advisory_xact_lock(:key)")
                .param("key", family.getMostSignificantBits()).query((row, index) -> true).single();
    }

    private void revokeFamily(UUID family) {
        jdbc.sql("UPDATE refresh_tokens SET revoked = TRUE WHERE family = :family")
                .param("family", family).update();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid_refresh_token", "Please sign in again");
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
