package com.righthand.billing.repository;

import com.righthand.billing.entity.BillingRefundEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BillingRefundRepository
        extends JpaRepository<BillingRefundEntity, Long>, JpaSpecificationExecutor<BillingRefundEntity> {
    boolean existsBySourceTraceId(String sourceTraceId);

    long countByUserId(long userId);

    long countByBizType(String bizType);
}
