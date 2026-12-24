package com.vaibhav.jobtracker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.vaibhav.jobtracker.user.AppUser;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-that-is-at-least-32-chars-long!!";

    @Test
    void generatedTokenRoundTripsAndValidates() {
        JwtService jwtService = new JwtService(SECRET, 60_000L);
        AppUser user = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");

        String token = jwtService.generateToken(user);

        assertThat(jwtService.extractEmail(token)).isEqualTo("vaibhav@example.com");
        assertThat(jwtService.isTokenValid(token, "vaibhav@example.com")).isTrue();
        assertThat(jwtService.isTokenValid(token, "someone-else@example.com")).isFalse();
    }

    @Test
    void expiredTokenIsInvalid() {
        JwtService jwtService = new JwtService(SECRET, -1_000L);
        AppUser user = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");

        String token = jwtService.generateToken(user);

        assertThat(jwtService.isTokenValid(token, "vaibhav@example.com")).isFalse();
    }

    @Test
    void tamperedTokenIsInvalid() {
        JwtService jwtService = new JwtService(SECRET, 60_000L);
        AppUser user = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");
        String token = jwtService.generateToken(user);

        assertThat(jwtService.isTokenValid(token + "tampered", "vaibhav@example.com")).isFalse();
    }

    @Test
    void shortSecretIsRejected() {
        assertThatThrownBy(() -> new JwtService("too-short", 60_000L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
    }
}
