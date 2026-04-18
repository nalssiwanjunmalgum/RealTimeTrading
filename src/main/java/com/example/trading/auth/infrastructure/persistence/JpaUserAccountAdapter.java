package com.example.trading.auth.infrastructure.persistence;

import com.example.trading.auth.application.AuthUser;
import com.example.trading.auth.application.UserAccountPort;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class JpaUserAccountAdapter implements UserAccountPort {

    private static final BigDecimal DEFAULT_INITIAL_CASH = new BigDecimal("1000000.0000");

    private final UserJpaRepository users;
    private final PortfolioJpaRepository portfolios;
    private final Clock clock;

    public JpaUserAccountAdapter(UserJpaRepository users, PortfolioJpaRepository portfolios, Clock clock) {
        this.users = users;
        this.portfolios = portfolios;
        this.clock = clock;
    }

    @Override
    public boolean existsByEmail(String email) {
        return users.existsByEmail(email);
    }

    @Override
    public AuthUser createUserWithDefaultPortfolio(String email, String passwordHash, String name) {
        Instant now = Instant.now(clock);
        UserJpaEntity user = users.save(new UserJpaEntity(email, passwordHash, name, now, now));
        portfolios.save(new PortfolioJpaEntity(user.getId(), DEFAULT_INITIAL_CASH, BigDecimal.ZERO, now, now));
        return toAuthUser(user);
    }

    @Override
    public Optional<AuthUser> findByEmail(String email) {
        return users.findByEmail(email).map(this::toAuthUser);
    }

    private AuthUser toAuthUser(UserJpaEntity user) {
        return new AuthUser(user.getId(), user.getEmail(), user.getPasswordHash(), user.getName());
    }
}
