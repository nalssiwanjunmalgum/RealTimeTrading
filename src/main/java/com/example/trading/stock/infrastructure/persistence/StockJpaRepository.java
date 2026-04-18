package com.example.trading.stock.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockJpaRepository extends JpaRepository<StockJpaEntity, Long> {

    Optional<StockJpaEntity> findByStockCode(String stockCode);
}
