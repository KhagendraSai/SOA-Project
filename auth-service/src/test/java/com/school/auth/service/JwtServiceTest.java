package com.school.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "EduPulseAcademy-PS031-Test-JWT-Secret-Key-For-Unit-Tests";

    private final JwtService jwtService = new JwtService(SECRET, 3_600_000L);

    @Test
    @DisplayName("Generated token carries username, role, issuer and a future expiration")
    void generateTokenContainsExpectedClaims() {
        String token = jwtService.generateToken("admin", "ADMIN");

        assertThat(token.split("\\.")).hasSize(3);
        Claims claims = jwtService.parseClaims(token);
        assertThat(claims.getSubject()).isEqualTo("admin");
        assertThat(claims.get(JwtService.ROLE_CLAIM, String.class)).isEqualTo("ADMIN");
        assertThat(claims.getIssuer()).isEqualTo(JwtService.ISSUER);
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
        assertThat(jwtService.extractUsername(token)).isEqualTo("admin");
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("A freshly generated token is valid")
    void freshTokenIsValid() {
        assertThat(jwtService.isValid(jwtService.generateToken("faculty1", "FACULTY"))).isTrue();
    }

    @Test
    @DisplayName("A token whose payload was tampered with fails signature validation")
    void tamperedTokenIsRejected() {
        String[] adminToken = jwtService.generateToken("admin", "ADMIN").split("\\.");
        String[] facultyToken = jwtService.generateToken("faculty1", "FACULTY").split("\\.");
        // Keep the FACULTY signature but swap in a payload claiming ADMIN
        String forged = facultyToken[0] + "." + adminToken[1] + "." + facultyToken[2];

        assertThat(jwtService.isValid(forged)).isFalse();
        assertThatThrownBy(() -> jwtService.parseClaims(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("A token signed with a different secret is rejected")
    void tokenWithForeignSignatureIsRejected() {
        JwtService otherIssuer = new JwtService("Another-Completely-Different-Secret-Key-0987654321", 3_600_000L);
        String foreignToken = otherIssuer.generateToken("admin", "ADMIN");

        assertThat(jwtService.isValid(foreignToken)).isFalse();
    }

    @Test
    @DisplayName("An expired token raises ExpiredJwtException and is not valid")
    void expiredTokenIsRejected() {
        JwtService expiredIssuer = new JwtService(SECRET, -60_000L);
        String expired = expiredIssuer.generateToken("admin", "ADMIN");

        assertThat(jwtService.isValid(expired)).isFalse();
        assertThatThrownBy(() -> jwtService.parseClaims(expired)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("Malformed and empty tokens are not valid")
    void malformedTokensAreRejected() {
        assertThat(jwtService.isValid("not-a-jwt")).isFalse();
        assertThat(jwtService.isValid("")).isFalse();
    }

    @Test
    @DisplayName("Secrets shorter than 32 bytes are refused at startup")
    void shortSecretIsRefused() {
        assertThatThrownBy(() -> new JwtService("too-short", 1000L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Expiration is reported in seconds")
    void expirationInSeconds() {
        assertThat(jwtService.getExpirationSeconds()).isEqualTo(3600L);
    }
}
