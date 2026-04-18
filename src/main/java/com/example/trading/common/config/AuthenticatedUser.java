package com.example.trading.common.config;

import java.security.Principal;

public record AuthenticatedUser(Long userId, String email) implements Principal {

    @Override
    public String getName() {
        return userId.toString();
    }
}
