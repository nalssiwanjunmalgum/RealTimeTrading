package com.example.trading.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2026-04-15T00:00:00Z");

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void pessimisticLockingFailureReturnsConcurrencyConflict() {
        ResponseEntity<ErrorResponse> response =
                handler.handleConcurrencyConflict(new CannotAcquireLockException("database vendor details"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("CONCURRENCY_CONFLICT");
        assertThat(response.getBody().message()).isEqualTo("request conflicted with another transaction; retry later");
        assertThat(response.getBody().message()).doesNotContain("database vendor details");
        assertThat(response.getBody().timestamp()).isEqualTo(NOW);
    }
}
