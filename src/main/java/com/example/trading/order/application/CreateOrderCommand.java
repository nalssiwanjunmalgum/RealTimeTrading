package com.example.trading.order.application;

import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderType;
import java.math.BigDecimal;

public record CreateOrderCommand(
        Long userId, Long stockId, OrderSide side, OrderType orderType, BigDecimal limitPrice, long quantity) {}
