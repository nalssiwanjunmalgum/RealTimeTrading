package com.example.trading.stock.application;

import com.example.trading.common.domain.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockQueryService {

    private final StockQueryPort stocks;

    public StockQueryService(StockQueryPort stocks) {
        this.stocks = stocks;
    }

    @Transactional(readOnly = true)
    public List<StockView> findAll() {
        return stocks.findAll();
    }

    @Transactional(readOnly = true)
    public StockView findById(Long stockId) {
        return stocks.findById(stockId)
                .orElseThrow(() -> new ResourceNotFoundException("stock not found: " + stockId));
    }
}
