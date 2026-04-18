package com.example.trading.portfolio.application;

import com.example.trading.common.domain.ResourceNotFoundException;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaRepository;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PortfolioQueryService {

    private final PortfolioJpaRepository portfolios;
    private final PortfolioStockJpaRepository portfolioStocks;
    private final StockJpaRepository stocks;

    public PortfolioQueryService(
            PortfolioJpaRepository portfolios, PortfolioStockJpaRepository portfolioStocks, StockJpaRepository stocks) {
        this.portfolios = portfolios;
        this.portfolioStocks = portfolioStocks;
        this.stocks = stocks;
    }

    @Transactional(readOnly = true)
    public PortfolioView findByUserId(Long userId) {
        PortfolioJpaEntity portfolio = portfolios.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("portfolio not found for user: " + userId));
        List<PortfolioHoldingView> holdings = portfolioStocks.findByPortfolioIdOrderByStockIdAsc(portfolio.getId()).stream()
                .map(this::toHoldingView)
                .toList();
        return new PortfolioView(
                portfolio.getId(),
                portfolio.getUserId(),
                portfolio.getAvailableCash(),
                portfolio.getReservedCash(),
                portfolio.getCreatedAt(),
                portfolio.getUpdatedAt(),
                holdings);
    }

    private PortfolioHoldingView toHoldingView(PortfolioStockJpaEntity holding) {
        StockJpaEntity stock = stocks.findById(holding.getStockId())
                .orElseThrow(() -> new ResourceNotFoundException("stock not found: " + holding.getStockId()));
        return new PortfolioHoldingView(
                holding.getStockId(),
                stock.getStockCode(),
                stock.getStockName(),
                holding.getQuantity(),
                holding.getReservedQuantity(),
                holding.getSellableQuantity(),
                holding.getAverageBuyPrice(),
                holding.getUpdatedAt());
    }
}
