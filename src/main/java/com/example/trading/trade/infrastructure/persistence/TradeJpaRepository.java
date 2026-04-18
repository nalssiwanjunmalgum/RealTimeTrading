package com.example.trading.trade.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TradeJpaRepository extends JpaRepository<TradeJpaEntity, Long> {

    List<TradeJpaEntity> findByStockIdOrderByExecutedAtDesc(Long stockId);

    @Query("""
            select trade
            from TradeJpaEntity trade
            where trade.buyOrderId in :orderIds
               or trade.sellOrderId in :orderIds
            order by trade.executedAt desc, trade.id desc
            """)
    List<TradeJpaEntity> findByParticipatingOrderIds(@Param("orderIds") List<Long> orderIds);
}
