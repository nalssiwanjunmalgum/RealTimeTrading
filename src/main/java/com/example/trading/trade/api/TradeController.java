package com.example.trading.trade.api;

import com.example.trading.common.config.AuthenticatedUser;
import com.example.trading.trade.application.TradeQueryService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/trades")
public class TradeController {

    private final TradeQueryService tradeQueryService;

    public TradeController(TradeQueryService tradeQueryService) {
        this.tradeQueryService = tradeQueryService;
    }

    @GetMapping
    public List<TradeResponse> findMine(@AuthenticationPrincipal AuthenticatedUser user) {
        return tradeQueryService.findMine(user.userId()).stream().map(TradeResponse::from).toList();
    }
}
