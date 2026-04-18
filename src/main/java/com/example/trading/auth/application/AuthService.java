package com.example.trading.auth.application;

import com.example.trading.common.domain.DomainRuleViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserAccountPort users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(UserAccountPort users, PasswordEncoder passwordEncoder, JwtTokenService jwtTokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public AuthResult signup(String email, String password, String name) {
        if (users.existsByEmail(email)) {
            throw new DomainRuleViolationException("email already exists");
        }
        AuthUser user = users.createUserWithDefaultPortfolio(email, passwordEncoder.encode(password), name);
        return toAuthResult(user);
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String password) {
        AuthUser user = users.findByEmail(email)
                .filter(candidate -> passwordEncoder.matches(password, candidate.passwordHash()))
                .orElseThrow(() -> new DomainRuleViolationException("invalid email or password"));
        return toAuthResult(user);
    }

    private AuthResult toAuthResult(AuthUser user) {
        return new AuthResult(user.id(), user.email(), user.name(), jwtTokenService.createToken(user.id(), user.email()));
    }
}
