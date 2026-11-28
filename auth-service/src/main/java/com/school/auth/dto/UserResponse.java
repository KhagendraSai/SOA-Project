package com.school.auth.dto;

import com.school.auth.entity.User;

/**
 * Public view of a user. The password hash is never exposed.
 */
public record UserResponse(
        Long id,
        String username,
        String email,
        String role,
        boolean enabled
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled());
    }
}
