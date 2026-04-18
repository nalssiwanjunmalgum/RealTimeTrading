package com.example.trading.infrastructure.outbox.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumedOutboxEventJpaRepository
        extends JpaRepository<ConsumedOutboxEventJpaEntity, ConsumedOutboxEventId> {}
