package com.righthand.billing.repository;

import com.righthand.billing.entity.BillingQuoteEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingQuoteRepository extends JpaRepository<BillingQuoteEntity, Long> {
    Page<BillingQuoteEntity> findByUserIdOrderByIdDesc(long userId, Pageable pageable);

    Page<BillingQuoteEntity> findByUserIdAndModelCodeOrderByIdDesc(
            long userId, String modelCode, Pageable pageable);

    long countByUserId(long userId);
}
