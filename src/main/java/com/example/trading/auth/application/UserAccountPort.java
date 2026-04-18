package com.example.trading.auth.application;

import java.util.Optional;

public interface UserAccountPort {

    boolean existsByEmail(String email);

    AuthUser createUserWithDefaultPortfolio(String email, String passwordHash, String name);

    Optional<AuthUser> findByEmail(String email);
}
