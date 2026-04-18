package com.example.trading.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.trading.auth.application.JwtTokenService.InvalidTokenException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    @Test
    void createAndParseToken() {
        JwtTokenService tokenService = tokenServiceAt(Instant.parse("2026-01-01T00:00:00Z"), 60);

        String token = tokenService.createToken(1L, "user@example.com");

        JwtTokenService.TokenClaims claims = tokenService.parse(token);
        assertThat(claims.userId()).isEqualTo(1L);
        assertThat(claims.email()).isEqualTo("user@example.com");
    }

    @Test
    void parseRejectsTamperedToken() {
        JwtTokenService tokenService = tokenServiceAt(Instant.parse("2026-01-01T00:00:00Z"), 60);
        String token = tokenService.createToken(1L, "user@example.com");

        assertThatThrownBy(() -> tokenService.parse(token + "x")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void parseRejectsExpiredToken() {
        JwtTokenService tokenService = tokenServiceAt(Instant.parse("2026-01-01T00:00:00Z"), 0);
        String token = tokenService.createToken(1L, "user@example.com");

        assertThatThrownBy(() -> tokenService.parse(token)).isInstanceOf(InvalidTokenException.class);
    }

    private static JwtTokenService tokenServiceAt(Instant instant, long ttlMinutes) {
        return new JwtTokenService(
                new ObjectMapper(),
                Clock.fixed(instant, ZoneOffset.UTC),
                "test-secret-for-jwt-token-service",
                ttlMinutes);
    }
}
