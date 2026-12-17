package com.righthand.billing.repository;

import com.righthand.billing.entity.BillingPriceMultiplierEntity;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillingPriceMultiplierRepository
        extends JpaRepository<BillingPriceMultiplierEntity, Long>,
                JpaSpecificationExecutor<BillingPriceMultiplierEntity> {
    @Query("select rule from BillingPriceMultiplierEntity rule"
            + " where rule.enabled = true and rule.effectiveFrom <= :at"
            + " and (rule.effectiveTo is null or rule.effectiveTo > :at)"
            + " and (rule.scopeType = 'GLOBAL'"
            + " or (rule.scopeType = 'CAPABILITY' and rule.scopeValue = :capability)"
            + " or (rule.scopeType = 'MODEL' and rule.scopeValue = :modelCode))")
    List<BillingPriceMultiplierEntity> findEffectiveCandidates(
            @Param("at") Instant at, @Param("capability") String capability, @Param("modelCode") String modelCode);

    boolean existsByScopeTypeAndScopeValueAndEffectiveFrom(
            String scopeType, String scopeValue, Instant effectiveFrom);

    boolean existsByScopeTypeAndScopeValueAndEffectiveFromAndIdNot(
            String scopeType, String scopeValue, Instant effectiveFrom, long id);
}
