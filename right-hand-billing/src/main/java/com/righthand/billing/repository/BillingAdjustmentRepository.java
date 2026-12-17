package com.righthand.billing.repository;

import com.righthand.billing.entity.BillingAdjustmentEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BillingAdjustmentRepository
        extends JpaRepository<BillingAdjustmentEntity, Long>,
                JpaSpecificationExecutor<BillingAdjustmentEntity> {
    Optional<BillingAdjustmentEntity> findByIdempotencyKey(String idempotencyKey);

    long countByUserId(long userId);
}
