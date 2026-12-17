package com.righthand.billing.repository;

import com.righthand.billing.entity.BalanceLogEntity;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BalanceLogRepository
        extends JpaRepository<BalanceLogEntity, Long>, JpaSpecificationExecutor<BalanceLogEntity> {
    boolean existsByTraceIdAndChangeType(String traceId, String changeType);

    Page<BalanceLogEntity> findByUserIdOrderByIdDesc(long userId, Pageable pageable);

    List<BalanceLogEntity> findAllByUserIdOrderByIdDesc(long userId);

    List<BalanceLogEntity> findByTraceIdOrderByIdAsc(String traceId);

    List<BalanceLogEntity> findByBizTypeAndBizIdOrderByIdAsc(String bizType, long bizId);
}
