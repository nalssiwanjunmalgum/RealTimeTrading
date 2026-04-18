package com.example.trading.portfolio.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioStockJpaRepository extends JpaRepository<PortfolioStockJpaEntity, Long> {

    Optional<PortfolioStockJpaEntity> findByPortfolioIdAndStockId(Long portfolioId, Long stockId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select holding
            from PortfolioStockJpaEntity holding
            where holding.portfolioId = :portfolioId
              and holding.stockId = :stockId
            """)
    Optional<PortfolioStockJpaEntity> findByPortfolioIdAndStockIdForUpdate(
            @Param("portfolioId") Long portfolioId, @Param("stockId") Long stockId);

    List<PortfolioStockJpaEntity> findByPortfolioIdOrderByStockIdAsc(Long portfolioId);
}
