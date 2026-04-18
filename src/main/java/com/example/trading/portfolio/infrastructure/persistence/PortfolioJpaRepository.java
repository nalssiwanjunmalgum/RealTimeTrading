package com.example.trading.portfolio.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioJpaRepository extends JpaRepository<PortfolioJpaEntity, Long> {

    Optional<PortfolioJpaEntity> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select portfolio
            from PortfolioJpaEntity portfolio
            where portfolio.userId = :userId
            """)
    Optional<PortfolioJpaEntity> findByUserIdForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select portfolio
            from PortfolioJpaEntity portfolio
            where portfolio.id = :id
            """)
    Optional<PortfolioJpaEntity> findByIdForUpdate(@Param("id") Long id);
}
