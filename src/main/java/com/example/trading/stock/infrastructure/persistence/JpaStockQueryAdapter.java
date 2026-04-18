package com.example.trading.stock.infrastructure.persistence;

import com.example.trading.stock.application.StockQueryPort;
import com.example.trading.stock.application.StockView;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class JpaStockQueryAdapter implements StockQueryPort {

    private final StockJpaRepository stocks;

    public JpaStockQueryAdapter(StockJpaRepository stocks) {
        this.stocks = stocks;
    }

    @Override
    public List<StockView> findAll() {
        return stocks.findAll().stream()
                .sorted(Comparator.comparing(StockJpaEntity::getStockCode))
                .map(this::toView)
                .toList();
    }

    @Override
    public Optional<StockView> findById(Long stockId) {
        return stocks.findById(stockId).map(this::toView);
    }

    private StockView toView(StockJpaEntity stock) {
        return new StockView(
                stock.getId(),
                stock.getStockCode(),
                stock.getStockName(),
                stock.getLastTradedPrice(),
                stock.getTradingStatus(),
                stock.getUpdatedAt());
    }
}
