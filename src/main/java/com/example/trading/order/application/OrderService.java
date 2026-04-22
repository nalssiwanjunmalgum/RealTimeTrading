package com.example.trading.order.application;

import com.example.trading.common.domain.DomainRuleViolationException;
import com.example.trading.common.domain.ResourceNotFoundException;
import com.example.trading.common.observability.CountConcurrencyConflict;
import com.example.trading.infrastructure.outbox.OrderCreatedOutboxWriter;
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
import com.example.trading.realtime.application.RealtimeUpdatePublisher;
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderJpaRepository orders;
    private final PortfolioJpaRepository portfolios;
    private final PortfolioStockJpaRepository portfolioStocks;
    private final StockJpaRepository stocks;
    private final OrderCreatedOutboxWriter outboxWriter;
    private final RealtimeUpdatePublisher realtimeUpdatePublisher;
    private final Clock clock;

    public OrderService(
            OrderJpaRepository orders,
            PortfolioJpaRepository portfolios,
            PortfolioStockJpaRepository portfolioStocks,
            StockJpaRepository stocks,
            OrderCreatedOutboxWriter outboxWriter,
            RealtimeUpdatePublisher realtimeUpdatePublisher,
            Clock clock) {
        this.orders = orders;
        this.portfolios = portfolios;
        this.portfolioStocks = portfolioStocks;
        this.stocks = stocks;
        this.outboxWriter = outboxWriter;
        this.realtimeUpdatePublisher = realtimeUpdatePublisher;
        this.clock = clock;
    }

    @Transactional
    @CountConcurrencyConflict(component = "order.create")
    public OrderView create(CreateOrderCommand command) {
        validateCreateCommand(command);
        Instant now = Instant.now(clock);
        PortfolioJpaEntity portfolio = portfolios.findByUserIdForUpdate(command.userId())
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found for user: " + command.userId()));
        StockJpaEntity stock = stocks.findById(command.stockId())
                .orElseThrow(() -> new ResourceNotFoundException("stock not found: " + command.stockId()));

        if (stock.getTradingStatus() != TradingStatus.ACTIVE) {
            throw new DomainRuleViolationException("stock is not active");
        }

        BigDecimal reservationPrice = null;
        if (command.side() == OrderSide.BUY) {
            reservationPrice = buyReservationPrice(command, stock);
            portfolio.reserveCash(reservationPrice.multiply(BigDecimal.valueOf(command.quantity())), now);
        } else {
            PortfolioStockJpaEntity holding = portfolioStocks
                    .findByPortfolioIdAndStockIdForUpdate(portfolio.getId(), stock.getId())
                    .orElseThrow(() -> new DomainRuleViolationException("sellable quantity is insufficient"));
            holding.reserve(command.quantity(), now);
        }

        OrderJpaEntity order = orders.save(new OrderJpaEntity(
                command.userId(),
                portfolio.getId(),
                stock.getId(),
                command.side(),
                command.orderType(),
                command.limitPrice(),
                reservationPrice,
                command.quantity(),
                0,
                command.quantity(),
                BigDecimal.ZERO,
                OrderStatus.OPEN,
                now,
                now,
                null));
        outboxWriter.appendOrderCreated(order.getId(), now);
        OrderView view = toView(order);
        realtimeUpdatePublisher.publishOrder(
                command.userId(), RealtimeOrderUpdate.from(RealtimeEventType.ORDER_CREATED, view, now));
        realtimeUpdatePublisher.publishPortfolio(command.userId(), RealtimePortfolioUpdate.updated(command.userId(), now));
        return view;
    }

    @Transactional
    @CountConcurrencyConflict(component = "order.cancel")
    public OrderView cancel(Long userId, Long orderId) {
        Instant now = Instant.now(clock);
        OrderJpaEntity order = orders.findByIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("order not found: " + orderId));
        if (order.getRemainingQuantity() <= 0) {
            throw new DomainRuleViolationException("order has no remaining quantity");
        }

        if (order.getSide() == OrderSide.BUY) {
            PortfolioJpaEntity portfolio = portfolios.findByIdForUpdate(order.getPortfolioId())
                    .orElseThrow(() -> new ResourceNotFoundException("portfolio not found: " + order.getPortfolioId()));
            portfolio.releaseReservedCash(
                    order.getReservationPrice().multiply(BigDecimal.valueOf(order.getRemainingQuantity())), now);
        } else {
            PortfolioStockJpaEntity holding = portfolioStocks
                    .findByPortfolioIdAndStockIdForUpdate(order.getPortfolioId(), order.getStockId())
                    .orElseThrow(() -> new ResourceNotFoundException("portfolio stock not found"));
            holding.releaseReserved(order.getRemainingQuantity(), now);
        }

        order.cancel(now);
        OrderView view = toView(order);
        realtimeUpdatePublisher.publishOrder(userId, RealtimeOrderUpdate.from(RealtimeEventType.ORDER_CANCELLED, view, now));
        realtimeUpdatePublisher.publishPortfolio(userId, RealtimePortfolioUpdate.updated(userId, now));
        return view;
    }

    @Transactional(readOnly = true)
    public List<OrderView> findAll(Long userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(OrderService::toView).toList();
    }

    @Transactional(readOnly = true)
    public OrderView findById(Long userId, Long orderId) {
        return orders.findByIdAndUserId(orderId, userId)
                .map(OrderService::toView)
                .orElseThrow(() -> new ResourceNotFoundException("order not found: " + orderId));
    }

    private BigDecimal buyReservationPrice(CreateOrderCommand command, StockJpaEntity stock) {
        if (command.orderType() == OrderType.LIMIT) {
            return command.limitPrice();
        }
        BigDecimal lastTradedPrice = stock.getLastTradedPrice();
        if (lastTradedPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainRuleViolationException("market buy requires positive last traded price");
        }
        return lastTradedPrice;
    }

    private static void validateCreateCommand(CreateOrderCommand command) {
        if (command.userId() == null || command.userId() <= 0) {
            throw new IllegalArgumentException("userId must be positive");
        }
        if (command.stockId() == null || command.stockId() <= 0) {
            throw new IllegalArgumentException("stockId must be positive");
        }
        if (command.quantity() <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (command.side() == null) {
            throw new IllegalArgumentException("side must not be null");
        }
        if (command.orderType() == null) {
            throw new IllegalArgumentException("orderType must not be null");
        }
        if (command.orderType() == OrderType.LIMIT
                && (command.limitPrice() == null || command.limitPrice().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new DomainRuleViolationException("limit order requires positive limitPrice");
        }
        if (command.orderType() == OrderType.MARKET && command.limitPrice() != null) {
            throw new DomainRuleViolationException("market order limitPrice must be null");
        }
    }

    private static OrderView toView(OrderJpaEntity order) {
        return new OrderView(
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
