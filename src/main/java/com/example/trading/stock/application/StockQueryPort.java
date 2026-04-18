package com.example.trading.stock.application;

import java.util.List;
import java.util.Optional;

public interface StockQueryPort {

    List<StockView> findAll();

    Optional<StockView> findById(Long stockId);
}
