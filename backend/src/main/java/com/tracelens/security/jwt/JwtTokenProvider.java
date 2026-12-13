package com.tracelens.security.jwt;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.security.principal.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Generates and validates HMAC-SHA256 signed JWT access tokens.
 */
@Component
public class JwtTokenProvider {

    private static final int MIN_SECRET_BYTES = 32;
    private static final String CLAIM_ORG_ID = "orgId";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_EMAIL = "email";

    private final SecretKey signingKey;
    private final String issuer;
    private final long accessExpirationMs;

    public JwtTokenProvider(AppProperties appProperties) {
        AppProperties.Security.Jwt jwt = appProperties.security().jwt();
        if (jwt.secret() == null || jwt.secret().isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable must be configured");
        }
        byte[] keyBytes = jwt.secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes for HS256 signing");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.issuer = jwt.issuer();
        this.accessExpirationMs = jwt.accessExpirationMs();
    }

    public String generateAccessToken(UserPrincipal principal) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(accessExpirationMs);
        return Jwts.builder()
                .subject(principal.getUserId().toString())
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim(CLAIM_ORG_ID, principal.getOrganizationId().toString())
                .claim(CLAIM_ROLE, principal.getRole().name())
                .claim(CLAIM_EMAIL, principal.getEmail())
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public JwtClaims parseAndValidate(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String subject = claims.getSubject();
        String orgIdRaw = claims.get(CLAIM_ORG_ID, String.class);
        String roleRaw = claims.get(CLAIM_ROLE, String.class);
        if (subject == null || orgIdRaw == null || roleRaw == null) {
            throw new JwtException("Missing required claims in access token");
        }
        return new JwtClaims(
                UUID.fromString(subject),
                UUID.fromString(orgIdRaw),
                RoleName.valueOf(roleRaw)
        );
    }

    public long getAccessExpirationSeconds() {
        return Math.max(1L, accessExpirationMs / 1000L);
    }

    public record JwtClaims(UUID userId, UUID organizationId, RoleName role) {
    }
}
