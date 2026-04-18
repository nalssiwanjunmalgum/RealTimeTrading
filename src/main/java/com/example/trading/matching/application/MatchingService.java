package com.example.trading.matching.application;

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
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchingService {

    private static final List<OrderStatus> MATCHABLE_STATUSES = List.of(OrderStatus.OPEN, OrderStatus.PARTIALLY_FILLED);

    private final OrderJpaRepository orders;
    private final PortfolioJpaRepository portfolios;
    private final PortfolioStockJpaRepository portfolioStocks;
    private final StockJpaRepository stocks;
    private final TradeJpaRepository trades;
    private final RealtimeUpdatePublisher realtimeUpdatePublisher;
    private final Clock clock;

    public MatchingService(
            OrderJpaRepository orders,
            PortfolioJpaRepository portfolios,
            PortfolioStockJpaRepository portfolioStocks,
            StockJpaRepository stocks,
            TradeJpaRepository trades,
            RealtimeUpdatePublisher realtimeUpdatePublisher,
            Clock clock) {
        this.orders = orders;
        this.portfolios = portfolios;
        this.portfolioStocks = portfolioStocks;
        this.stocks = stocks;
        this.trades = trades;
        this.realtimeUpdatePublisher = realtimeUpdatePublisher;
        this.clock = clock;
    }

    public void match(OrderJpaEntity incomingOrder) {
        StockJpaEntity stock = stocks.findById(incomingOrder.getStockId())
                .orElseThrow(() -> new ResourceNotFoundException("stock not found: " + incomingOrder.getStockId()));
        List<Long> candidateIds = candidateIdsFor(incomingOrder);
        for (Long candidateId : candidateIds) {
            if (incomingOrder.getRemainingQuantity() == 0) {
                return;
            }
            OrderJpaEntity candidate = orders.findByIdForUpdateSkipLocked(candidateId)
                    .orElse(null);
            if (candidate == null) {
                continue;
            }
            if (!MATCHABLE_STATUSES.contains(candidate.getStatus()) || candidate.getRemainingQuantity() == 0) {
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
            settle(incomingOrder, candidate, tradePrice, tradeQuantity, stock);
        }
    }

    @Transactional
    public void matchByOrderId(Long incomingOrderId) {
        OrderJpaEntity incomingOrder = orders.findByIdForUpdateSkipLocked(incomingOrderId)
                .orElse(null);
        if (incomingOrder == null) {
            return;
        }
        if (!MATCHABLE_STATUSES.contains(incomingOrder.getStatus()) || incomingOrder.getRemainingQuantity() == 0) {
            return;
        }
        match(incomingOrder);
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

        PortfolioJpaEntity buyerPortfolio = portfolios.findByIdForUpdate(buyOrder.getPortfolioId())
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found: " + buyOrder.getPortfolioId()));
        PortfolioJpaEntity sellerPortfolio = portfolios.findByIdForUpdate(sellOrder.getPortfolioId())
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found: " + sellOrder.getPortfolioId()));
        PortfolioStockJpaEntity sellerHolding = portfolioStocks
                .findByPortfolioIdAndStockIdForUpdate(sellOrder.getPortfolioId(), sellOrder.getStockId())
                .orElseThrow(() -> new ResourceNotFoundException("seller holding not found"));
        PortfolioStockJpaEntity buyerHolding = portfolioStocks
                .findByPortfolioIdAndStockIdForUpdate(buyOrder.getPortfolioId(), buyOrder.getStockId())
                .orElseGet(() -> portfolioStocks.save(new PortfolioStockJpaEntity(
                        buyOrder.getPortfolioId(), buyOrder.getStockId(), 0, 0, BigDecimal.ZERO, now)));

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
