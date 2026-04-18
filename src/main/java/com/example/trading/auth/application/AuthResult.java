package com.example.trading.auth.application;

public record AuthResult(Long userId, String email, String name, String accessToken) {}
