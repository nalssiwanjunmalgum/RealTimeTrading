package com.example.trading.user.domain;

import java.time.Instant;
import java.util.Objects;

public final class User {

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final String name;
    private final Instant createdAt;
    private final Instant updatedAt;

    public User(Long id, String email, String passwordHash, String name, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.email = requireText(email, "email");
        this.passwordHash = requireText(passwordHash, "passwordHash");
        this.name = requireText(name, "name");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    public Long id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public String name() {
        return name;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
