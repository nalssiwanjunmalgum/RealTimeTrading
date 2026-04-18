package com.example.trading.auth.application;

public record AuthUser(Long id, String email, String passwordHash, String name) {}
