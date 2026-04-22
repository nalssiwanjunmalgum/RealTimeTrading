package com.example.trading.infrastructure.outbox.persistence;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, Long> {

    List<OutboxEventJpaEntity> findTop50ByStatusOrderByIdAsc(OutboxEventStatus status);

    @Query("""
            SELECT e
            FROM OutboxEventJpaEntity e
            WHERE e.status = 'PENDING'
               OR (e.status = 'RETRYABLE_FAILED' AND e.nextAttemptAt <= :now)
            ORDER BY e.id ASC
            """)
    List<OutboxEventJpaEntity> findRelayCandidates(@Param("now") Instant now, Pageable pageable);

    Optional<OutboxEventJpaEntity> findByEventTypeAndPayload(String eventType, String payload);
}
