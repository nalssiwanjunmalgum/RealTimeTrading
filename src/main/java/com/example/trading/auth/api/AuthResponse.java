package com.example.trading.auth.api;

import com.example.trading.auth.application.AuthResult;

public record AuthResponse(Long userId, String email, String name, String accessToken, String tokenType) {

    public static AuthResponse from(AuthResult result) {
        return new AuthResponse(result.userId(), result.email(), result.name(), result.accessToken(), "Bearer");
    }
}
