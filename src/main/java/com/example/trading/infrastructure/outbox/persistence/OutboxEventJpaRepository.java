package com.example.trading.infrastructure.outbox.persistence;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, Long> {

    List<OutboxEventJpaEntity> findTop50ByStatusOrderByIdAsc(OutboxEventStatus status);

    Optional<OutboxEventJpaEntity> findByEventTypeAndPayload(String eventType, String payload);
}
