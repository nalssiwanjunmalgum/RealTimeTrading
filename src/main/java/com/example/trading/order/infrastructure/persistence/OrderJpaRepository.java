package com.example.trading.order.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderJpaRepository extends JpaRepository<OrderJpaEntity, Long> {

    List<OrderJpaEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<OrderJpaEntity> findByIdAndUserId(Long id, Long userId);

    @Query(value = """
            select *
            from orders
            where id = :id
              and user_id = :userId
            for update
            """, nativeQuery = true)
    Optional<OrderJpaEntity> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    List<OrderJpaEntity> findByIdIn(List<Long> ids);

    @Query("""
            select order.id
            from OrderJpaEntity order
            where order.stockId = :stockId
              and order.side = :side
              and order.status in :statuses
              and (
                  order.createdAt < :incomingCreatedAt
                  or (order.createdAt = :incomingCreatedAt and order.id < :incomingOrderId)
              )
            order by order.reservationPrice desc, order.createdAt asc, order.id asc
            """)
    List<Long> findBuyCandidateIds(
            @Param("stockId") Long stockId,
            @Param("side") OrderSide side,
            @Param("statuses") List<OrderStatus> statuses,
            @Param("incomingCreatedAt") Instant incomingCreatedAt,
            @Param("incomingOrderId") Long incomingOrderId);

    @Query("""
            select order.id
            from OrderJpaEntity order
            where order.stockId = :stockId
              and order.side = :side
              and order.status in :statuses
              and (
                  order.createdAt < :incomingCreatedAt
                  or (order.createdAt = :incomingCreatedAt and order.id < :incomingOrderId)
              )
            order by order.limitPrice asc, order.createdAt asc, order.id asc
            """)
    List<Long> findSellCandidateIds(
            @Param("stockId") Long stockId,
            @Param("side") OrderSide side,
            @Param("statuses") List<OrderStatus> statuses,
            @Param("incomingCreatedAt") Instant incomingCreatedAt,
            @Param("incomingOrderId") Long incomingOrderId);

    @Query(value = """
            select *
            from orders
            where id = :id
            for update
            """, nativeQuery = true)
    Optional<OrderJpaEntity> findByIdForUpdate(@Param("id") Long id);
}
