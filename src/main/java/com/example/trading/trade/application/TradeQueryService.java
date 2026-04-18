package com.example.trading.trade.application;

import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import com.example.trading.trade.infrastructure.persistence.TradeJpaEntity;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TradeQueryService {

    private final OrderJpaRepository orders;
    private final TradeJpaRepository trades;

    public TradeQueryService(OrderJpaRepository orders, TradeJpaRepository trades) {
        this.orders = orders;
        this.trades = trades;
    }

    @Transactional(readOnly = true)
    public List<TradeView> findMine(Long userId) {
        List<Long> orderIds = orders.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(order -> order.getId())
                .toList();
        if (orderIds.isEmpty()) {
            return List.of();
        }
        return trades.findByParticipatingOrderIds(orderIds).stream().map(this::toView).toList();
    }

    private TradeView toView(TradeJpaEntity trade) {
        return new TradeView(
                trade.getId(),
                trade.getBuyOrderId(),
                trade.getSellOrderId(),
                trade.getStockId(),
                trade.getTradePrice(),
                trade.getTradeQuantity(),
                trade.getExecutedAt());
    }
}
