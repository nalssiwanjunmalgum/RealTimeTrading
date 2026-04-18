package com.example.trading.common.api;

import java.time.Instant;

public record ErrorResponse(String code, String message, Instant timestamp) {}
