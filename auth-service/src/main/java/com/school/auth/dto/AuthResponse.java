package com.school.auth.dto;

/**
 * Returned after a successful login.
 *
 * @param token     signed JWT (HS256) carrying the username (sub) and role claims
 * @param tokenType always "Bearer"
 * @param expiresIn token lifetime in seconds
 */
public record AuthResponse(
        String token,
        String tokenType,
        long expiresIn,
        String username,
        String role
) {
}
