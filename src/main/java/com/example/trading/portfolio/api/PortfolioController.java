package com.example.trading.portfolio.api;

import com.example.trading.common.config.AuthenticatedUser;
import com.example.trading.portfolio.application.PortfolioQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/portfolio")
public class PortfolioController {

    private final PortfolioQueryService portfolioQueryService;

    public PortfolioController(PortfolioQueryService portfolioQueryService) {
        this.portfolioQueryService = portfolioQueryService;
    }

    @GetMapping
    public PortfolioResponse findMine(@AuthenticationPrincipal AuthenticatedUser user) {
        return PortfolioResponse.from(portfolioQueryService.findByUserId(user.userId()));
    }
}
