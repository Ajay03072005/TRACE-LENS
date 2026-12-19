package com.tracelens.security.jwt;

import com.tracelens.commons.config.AppProperties;
import com.tracelens.entity.auth.RoleName;
import com.tracelens.entity.user.AccountStatus;
import com.tracelens.security.principal.UserPrincipal;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static final String TEST_SECRET = "unit-test-secret-key-at-least-32-bytes-long!";
    private static final String OTHER_SECRET = "different-signing-key-at-least-32-bytes-long!";

    private AppProperties properties(long expirationMs) {
        return new AppProperties(
                new AppProperties.Cors(List.of("http://localhost:5173"), List.of("GET"), List.of("*"), true, 3600),
                new AppProperties.Pagination(20, 100),
                new AppProperties.Security(
                        new AppProperties.Security.Jwt(TEST_SECRET, "tracelens", expirationMs, 604800000L),
                        new AppProperties.Security.Cookie("tracelens_refresh_token", false, "Lax"),
                        new AppProperties.Security.RateLimit(5, 60),
                        new AppProperties.Security.PasswordReset(15),
                        null
                ),
                null
        );
    }

    private UserPrincipal samplePrincipal() {
        return new UserPrincipal(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Acme Org",
                "Jane Doe",
                "jane@acme.io",
                "hashed",
                RoleName.ADMIN,
                AccountStatus.ACTIVE
        );
    }

    @Test
    void generatesAndValidatesValidJwtToken() {
        JwtTokenProvider provider = new JwtTokenProvider(properties(900_000L));
        UserPrincipal principal = samplePrincipal();

        String token = provider.generateAccessToken(principal);
        JwtTokenProvider.JwtClaims claims = provider.parseAndValidate(token);

        assertThat(claims.userId()).isEqualTo(principal.getUserId());
        assertThat(claims.organizationId()).isEqualTo(principal.getOrganizationId());
        assertThat(claims.role()).isEqualTo(RoleName.ADMIN);
    }

    @Test
    void rejectsExpiredToken() {
        JwtTokenProvider provider = new JwtTokenProvider(properties(1000L));
        String expired = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("tracelens")
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .claim("orgId", UUID.randomUUID().toString())
                .claim("role", "ADMIN")
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> provider.parseAndValidate(expired))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsInvalidSignatureToken() {
        JwtTokenProvider provider = new JwtTokenProvider(properties(900_000L));
        String forged = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("tracelens")
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .claim("orgId", UUID.randomUUID().toString())
                .claim("role", "ADMIN")
                .signWith(Keys.hmacShaKeyFor(OTHER_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> provider.parseAndValidate(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTamperedTokenPayload() {
        JwtTokenProvider provider = new JwtTokenProvider(properties(900_000L));
        String token = provider.generateAccessToken(samplePrincipal());
        String[] parts = token.split("\\.");
        String tamperedPayload = parts[1].substring(0, parts[1].length() - 2) + "AA";
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThatThrownBy(() -> provider.parseAndValidate(tampered))
                .isInstanceOf(JwtException.class);
    }
}
