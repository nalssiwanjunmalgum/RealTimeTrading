package com.example.trading.order.api;

import com.example.trading.common.config.AuthenticatedUser;
import com.example.trading.order.application.CreateOrderCommand;
import com.example.trading.order.application.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(
            @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CreateOrderRequest request) {
        return OrderResponse.from(orderService.create(new CreateOrderCommand(
                user.userId(), request.stockId(), request.side(), request.orderType(), request.limitPrice(), request.quantity())));
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long orderId) {
        return OrderResponse.from(orderService.cancel(user.userId(), orderId));
    }

    @GetMapping
    public List<OrderResponse> findAll(@AuthenticationPrincipal AuthenticatedUser user) {
        return orderService.findAll(user.userId()).stream().map(OrderResponse::from).toList();
    }

    @GetMapping("/{orderId}")
    public OrderResponse findById(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long orderId) {
        return OrderResponse.from(orderService.findById(user.userId(), orderId));
    }
}
