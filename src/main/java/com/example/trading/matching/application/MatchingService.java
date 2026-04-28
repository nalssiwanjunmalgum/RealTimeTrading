package com.example.trading.matching.application;

import com.example.trading.common.observability.CountedFailure;
import com.example.trading.common.observability.ConsumeMatchingMetrics;
import com.example.trading.common.observability.MeasuredOperation;
import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.example.trading.common.domain.ResourceNotFoundException;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import com.example.trading.order.infrastructure.persistence.OrderJpaEntity;
import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaRepository;
import com.example.trading.realtime.application.RealtimeEventType;
import com.example.trading.realtime.application.RealtimeOrderUpdate;
import com.example.trading.realtime.application.RealtimePortfolioUpdate;
import com.example.trading.realtime.application.RealtimeQuoteUpdate;
import com.example.trading.realtime.application.RealtimeTradeUpdate;
import com.example.trading.realtime.application.RealtimeUpdatePublisher;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.trade.infrastructure.persistence.TradeJpaEntity;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnServiceRole({"all", "matching"})
public class MatchingService {

    private static final List<OrderStatus> MATCHABLE_STATUSES = List.of(OrderStatus.OPEN, OrderStatus.PARTIALLY_FILLED);

    private final OrderJpaRepository orders;
    private final PortfolioJpaRepository portfolios;
    private final PortfolioStockJpaRepository portfolioStocks;
    private final StockJpaRepository stocks;
    private final TradeJpaRepository trades;
    private final ConsumeMatchingMetrics consumeMatchingMetrics;
    private final RealtimeUpdatePublisher realtimeUpdatePublisher;
    private final Clock clock;

    public MatchingService(
            OrderJpaRepository orders,
            PortfolioJpaRepository portfolios,
            PortfolioStockJpaRepository portfolioStocks,
            StockJpaRepository stocks,
            TradeJpaRepository trades,
            ConsumeMatchingMetrics consumeMatchingMetrics,
            RealtimeUpdatePublisher realtimeUpdatePublisher,
            Clock clock) {
        this.orders = orders;
        this.portfolios = portfolios;
        this.portfolioStocks = portfolioStocks;
        this.stocks = stocks;
        this.trades = trades;
        this.consumeMatchingMetrics = consumeMatchingMetrics;
        this.realtimeUpdatePublisher = realtimeUpdatePublisher;
        this.clock = clock;
    }

    @Transactional
    @MeasuredOperation(metric = "trading.matching.total.duration.aspect", component = "matching-service")
    @CountedFailure(metric = "trading.matching.failures", component = "matching-service")
    public void matchByOrderId(Long incomingOrderId) {
        long matchingStartedAtNs = System.nanoTime();
        long candidateQueryNanos = 0L;
        long lockPairNanos = 0L;
        long settleNanos = 0L;
        long tradeCount = 0L;
        boolean success = false;
        try {
            OrderJpaEntity incomingSnapshot = orders.findById(incomingOrderId)
                    .orElse(null);
            if (incomingSnapshot == null || !isMatchable(incomingSnapshot)) {
                success = true;
                return;
            }

            StockJpaEntity stock = stocks.findById(incomingSnapshot.getStockId())
                    .orElseThrow(() -> new ResourceNotFoundException("stock not found: " + incomingSnapshot.getStockId()));
            long candidateStartedAtNs = System.nanoTime();
            List<Long> candidateIds = candidateIdsFor(incomingSnapshot);
            candidateQueryNanos = System.nanoTime() - candidateStartedAtNs;
            for (Long candidateId : candidateIds) {
                long lockPairStartedAtNs = System.nanoTime();
                Map<Long, OrderJpaEntity> lockedOrders = lockOrderPairInAscendingIdOrder(incomingOrderId, candidateId);
                lockPairNanos += System.nanoTime() - lockPairStartedAtNs;
                OrderJpaEntity incomingOrder = lockedOrders.get(incomingOrderId);
                OrderJpaEntity candidate = lockedOrders.get(candidateId);
                if (incomingOrder == null || candidate == null) {
                    continue;
                }
                if (!isMatchable(incomingOrder)) {
                    success = true;
                    return;
                }
                if (!isMatchable(candidate)) {
                    continue;
                }
                if (candidate.getUserId().equals(incomingOrder.getUserId())) {
                    continue;
                }
                if (!isCompatible(incomingOrder, candidate, stock)) {
                    continue;
                }
                long tradeQuantity = Math.min(incomingOrder.getRemainingQuantity(), candidate.getRemainingQuantity());
                BigDecimal tradePrice = tradePrice(incomingOrder, candidate, stock);
                long settleStartedAtNs = System.nanoTime();
                settle(incomingOrder, candidate, tradePrice, tradeQuantity, stock);
                settleNanos += System.nanoTime() - settleStartedAtNs;
                tradeCount += 1;
                if (incomingOrder.getRemainingQuantity() == 0) {
                    success = true;
                    return;
                }
            }
            success = true;
        } finally {
            consumeMatchingMetrics.recordMatchingCandidateQueryDuration(candidateQueryNanos);
            consumeMatchingMetrics.recordMatchingLockPairDuration(lockPairNanos);
            consumeMatchingMetrics.recordMatchingSettleDuration(settleNanos);
            consumeMatchingMetrics.incrementMatchingTrades(tradeCount);
            consumeMatchingMetrics.recordMatchingTotalDuration(
                    success ? "success" : "error", System.nanoTime() - matchingStartedAtNs);
        }
    }

    private List<Long> candidateIdsFor(OrderJpaEntity incomingOrder) {
        if (incomingOrder.getSide() == OrderSide.BUY) {
            return orders.findSellCandidateIds(
                    incomingOrder.getStockId(),
                    OrderSide.SELL,
                    MATCHABLE_STATUSES,
                    incomingOrder.getCreatedAt(),
                    incomingOrder.getId());
        }
        return orders.findBuyCandidateIds(
                incomingOrder.getStockId(),
                OrderSide.BUY,
                MATCHABLE_STATUSES,
                incomingOrder.getCreatedAt(),
                incomingOrder.getId());
    }

    private boolean isCompatible(OrderJpaEntity incomingOrder, OrderJpaEntity candidate, StockJpaEntity stock) {
        if (incomingOrder.getSide() == OrderSide.BUY) {
            return buyLimitPrice(incomingOrder).compareTo(sellLimitPrice(candidate, stock)) >= 0;
        }
        return buyLimitPrice(candidate).compareTo(sellLimitPrice(incomingOrder, stock)) >= 0;
    }

    private boolean isMatchable(OrderJpaEntity order) {
        return MATCHABLE_STATUSES.contains(order.getStatus()) && order.getRemainingQuantity() > 0;
    }

    private Map<Long, OrderJpaEntity> lockOrderPairInAscendingIdOrder(Long firstOrderId, Long secondOrderId) {
        if (firstOrderId.equals(secondOrderId)) {
            return Map.of();
        }
        long lowerId = Math.min(firstOrderId, secondOrderId);
        long higherId = Math.max(firstOrderId, secondOrderId);

        OrderJpaEntity lowerLocked = orders.findByIdForUpdate(lowerId).orElse(null);
        if (lowerLocked == null) {
            return Map.of();
        }
        OrderJpaEntity higherLocked = orders.findByIdForUpdate(higherId).orElse(null);
        if (higherLocked == null) {
            return Map.of();
        }
        Map<Long, OrderJpaEntity> lockedOrders = new HashMap<>(2);
        lockedOrders.put(lowerId, lowerLocked);
        lockedOrders.put(higherId, higherLocked);
        return lockedOrders;
    }

    private BigDecimal tradePrice(OrderJpaEntity incomingOrder, OrderJpaEntity restingOrder, StockJpaEntity stock) {
        if (restingOrder.getSide() == OrderSide.BUY) {
            return buyLimitPrice(restingOrder);
        }
        return sellLimitPrice(restingOrder, stock);
    }

    private BigDecimal buyLimitPrice(OrderJpaEntity order) {
        return order.getOrderType() == OrderType.LIMIT ? order.getLimitPrice() : order.getReservationPrice();
    }

    private BigDecimal sellLimitPrice(OrderJpaEntity order, StockJpaEntity stock) {
        return order.getOrderType() == OrderType.LIMIT ? order.getLimitPrice() : stock.getLastTradedPrice();
    }

    private void settle(
            OrderJpaEntity incomingOrder,
            OrderJpaEntity candidate,
            BigDecimal tradePrice,
            long tradeQuantity,
            StockJpaEntity stock) {
        Instant now = Instant.now(clock);
        OrderJpaEntity buyOrder = incomingOrder.getSide() == OrderSide.BUY ? incomingOrder : candidate;
        OrderJpaEntity sellOrder = incomingOrder.getSide() == OrderSide.SELL ? incomingOrder : candidate;

        Map<Long, PortfolioJpaEntity> lockedPortfolios =
                lockPortfoliosInAscendingIdOrder(buyOrder.getPortfolioId(), sellOrder.getPortfolioId());
        PortfolioJpaEntity buyerPortfolio = lockedPortfolios.get(buyOrder.getPortfolioId());
        PortfolioJpaEntity sellerPortfolio = lockedPortfolios.get(sellOrder.getPortfolioId());

        Map<Long, PortfolioStockJpaEntity> lockedHoldings =
                lockHoldingsInAscendingPortfolioIdOrder(buyOrder, sellOrder);
        PortfolioStockJpaEntity sellerHolding = lockedHoldings.get(sellOrder.getPortfolioId());
        if (sellerHolding == null) {
            throw new ResourceNotFoundException("seller holding not found");
        }
        PortfolioStockJpaEntity buyerHolding = lockedHoldings.get(buyOrder.getPortfolioId());
        if (buyerHolding == null) {
            buyerHolding = portfolioStocks.save(new PortfolioStockJpaEntity(
                    buyOrder.getPortfolioId(), buyOrder.getStockId(), 0, 0, BigDecimal.ZERO, now));
        }

        BigDecimal tradeNotional = tradePrice.multiply(BigDecimal.valueOf(tradeQuantity));
        BigDecimal reservedForFill = buyOrder.getReservationPrice().multiply(BigDecimal.valueOf(tradeQuantity));
        BigDecimal unusedReservation = reservedForFill.subtract(tradeNotional);

        buyerPortfolio.settleBuy(tradeNotional, unusedReservation, now);
        buyerHolding.applyBuy(tradeQuantity, tradePrice, now);
        sellerPortfolio.creditCash(tradeNotional, now);
        sellerHolding.settleSell(tradeQuantity, now);
        buyOrder.fill(tradeQuantity, tradePrice, now);
        sellOrder.fill(tradeQuantity, tradePrice, now);
        stock.updateLastTradedPrice(tradePrice, now);
        TradeJpaEntity trade = trades.save(new TradeJpaEntity(
                buyOrder.getId(), sellOrder.getId(), stock.getId(), tradePrice, tradeQuantity, now));
        publishRealtimeUpdates(buyOrder, sellOrder, stock, trade, now);
    }

    private Map<Long, PortfolioJpaEntity> lockPortfoliosInAscendingIdOrder(Long firstPortfolioId, Long secondPortfolioId) {
        long lowerId = Math.min(firstPortfolioId, secondPortfolioId);
        long higherId = Math.max(firstPortfolioId, secondPortfolioId);

        PortfolioJpaEntity lowerLocked = portfolios.findByIdForUpdate(lowerId)
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found: " + lowerId));
        PortfolioJpaEntity higherLocked = portfolios.findByIdForUpdate(higherId)
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found: " + higherId));

        Map<Long, PortfolioJpaEntity> lockedPortfolios = new HashMap<>(2);
        lockedPortfolios.put(lowerId, lowerLocked);
        lockedPortfolios.put(higherId, higherLocked);
        return lockedPortfolios;
    }

    private Map<Long, PortfolioStockJpaEntity> lockHoldingsInAscendingPortfolioIdOrder(
            OrderJpaEntity buyOrder, OrderJpaEntity sellOrder) {
        long lowerId = Math.min(buyOrder.getPortfolioId(), sellOrder.getPortfolioId());
        long higherId = Math.max(buyOrder.getPortfolioId(), sellOrder.getPortfolioId());

        Map<Long, PortfolioStockJpaEntity> lockedHoldings = new HashMap<>(2);
        portfolioStocks.findByPortfolioIdAndStockIdForUpdate(lowerId, buyOrder.getStockId())
                .ifPresent(holding -> lockedHoldings.put(lowerId, holding));
        portfolioStocks.findByPortfolioIdAndStockIdForUpdate(higherId, buyOrder.getStockId())
                .ifPresent(holding -> lockedHoldings.put(higherId, holding));
        return lockedHoldings;
    }

    private void publishRealtimeUpdates(
            OrderJpaEntity buyOrder, OrderJpaEntity sellOrder, StockJpaEntity stock, TradeJpaEntity trade, Instant now) {
        realtimeUpdatePublisher.publishOrder(
                buyOrder.getUserId(), RealtimeOrderUpdate.from(RealtimeEventType.ORDER_UPDATED, toOrderView(buyOrder), now));
        realtimeUpdatePublisher.publishOrder(
                sellOrder.getUserId(), RealtimeOrderUpdate.from(RealtimeEventType.ORDER_UPDATED, toOrderView(sellOrder), now));
        realtimeUpdatePublisher.publishPortfolio(
                buyOrder.getUserId(), RealtimePortfolioUpdate.updated(buyOrder.getUserId(), now));
        realtimeUpdatePublisher.publishPortfolio(
                sellOrder.getUserId(), RealtimePortfolioUpdate.updated(sellOrder.getUserId(), now));
        realtimeUpdatePublisher.publishQuote(
                RealtimeQuoteUpdate.updated(stock.getId(), stock.getLastTradedPrice(), now));
        realtimeUpdatePublisher.publishTrade(RealtimeTradeUpdate.created(
                trade.getId(),
                trade.getBuyOrderId(),
                trade.getSellOrderId(),
                trade.getStockId(),
                trade.getTradePrice(),
                trade.getTradeQuantity(),
                now));
    }

    private com.example.trading.order.application.OrderView toOrderView(OrderJpaEntity order) {
        return new com.example.trading.order.application.OrderView(
                order.getId(),
                order.getStockId(),
                order.getSide(),
                order.getOrderType(),
                order.getLimitPrice(),
                order.getReservationPrice(),
                order.getQuantity(),
                order.getFilledQuantity(),
                order.getRemainingQuantity(),
                order.getAvgFilledPrice(),
                order.getStatus(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getCancelledAt());
    }
}
