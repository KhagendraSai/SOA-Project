package com.school.attendance.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Builds real HS256 tokens shaped exactly like the ones issued by auth-service
 * (sub = username, role = ADMIN | FACULTY), so the service's JwtDecoder is exercised end to end.
 */
public final class TestJwt {

    private TestJwt() {
    }

    public static String token(String secret, String username, String role, Instant expiresAt) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(username)
                    .claim("role", role)
                    .issuer("edupulse-auth-service")
                    .issueTime(Date.from(expiresAt.minusSeconds(3600)))
                    .expirationTime(Date.from(expiresAt))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not sign test JWT", e);
        }
    }

    public static String valid(String secret, String role) {
        return token(secret, role.toLowerCase() + ".user", role, Instant.now().plusSeconds(3600));
    }

    public static String expired(String secret, String role) {
        return token(secret, role.toLowerCase() + ".user", role, Instant.now().minusSeconds(600));
    }
}
