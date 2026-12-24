package com.vaibhav.jobtracker.auth.dto;

import com.vaibhav.jobtracker.user.AppUser;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInMs,
        Long userId,
        String fullName,
        String email,
        String role) {

    public static AuthResponse of(String token, long expiresInMs, AppUser user) {
        return new AuthResponse(
                token, "Bearer", expiresInMs,
                user.getId(), user.getFullName(), user.getEmail(), user.getRole().name());
    }
}
