package com.example.trading.stock.api;

import com.example.trading.stock.application.StockQueryService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stocks")
public class StockController {

    private final StockQueryService stockQueryService;

    public StockController(StockQueryService stockQueryService) {
        this.stockQueryService = stockQueryService;
    }

    @GetMapping
    public List<StockResponse> findAll() {
        return stockQueryService.findAll().stream().map(StockResponse::from).toList();
    }

    @GetMapping("/{stockId}")
    public StockResponse findById(@PathVariable Long stockId) {
        return StockResponse.from(stockQueryService.findById(stockId));
    }
}
