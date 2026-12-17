package com.righthand.billing.repository;

import com.righthand.billing.entity.BillingAccountEntity;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillingAccountRepository extends JpaRepository<BillingAccountEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from BillingAccountEntity account where account.userId = :userId")
    Optional<BillingAccountEntity> findForUpdate(@Param("userId") long userId);

    Page<BillingAccountEntity> findAllByOrderByUserIdAsc(Pageable pageable);

    @Query("select count(account) from BillingAccountEntity account")
    long countAllAccounts();

    @Query("select sum(account.availableBalance) from BillingAccountEntity account")
    BigDecimal sumAvailableBalance();

    @Query("select sum(account.frozenBalance) from BillingAccountEntity account")
    BigDecimal sumFrozenBalance();

    @Query("select count(account) from BillingAccountEntity account where account.availableBalance > 0")
    long countPositiveBalanceAccounts();

    @Query("select count(account) from BillingAccountEntity account where account.frozenBalance > 0")
    long countFrozenAccounts();
}
