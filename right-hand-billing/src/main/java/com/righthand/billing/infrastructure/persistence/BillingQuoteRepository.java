package com.righthand.billing.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingQuoteRepository extends JpaRepository<BillingQuoteEntity, Long> {
    Page<BillingQuoteEntity> findByUserIdOrderByIdDesc(long userId, Pageable pageable);

    Page<BillingQuoteEntity> findByUserIdAndModelCodeOrderByIdDesc(
            long userId, String modelCode, Pageable pageable);

    long countByUserId(long userId);
}
