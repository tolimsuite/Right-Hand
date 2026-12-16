package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BalanceLogEntity;
import com.righthand.billing.infrastructure.persistence.BalanceLogRepository;
import com.righthand.billing.infrastructure.persistence.BillingAccountEntity;
import com.righthand.billing.infrastructure.persistence.BillingAccountRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {
    private static final String FREEZE = "FREEZE";
    private static final String SETTLE = "SETTLE";
    private static final String REFUND = "REFUND";
    private static final String BIZ_TYPE = "IMAGE_GENERATION";
    private static final int MAX_PAGE_SIZE = 100;

    private final BillingAccountRepository accountRepository;
    private final BalanceLogRepository balanceLogRepository;
    private final Clock clock;

    public BillingService(
            BillingAccountRepository accountRepository,
            BalanceLogRepository balanceLogRepository,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.balanceLogRepository = balanceLogRepository;
        this.clock = clock;
    }

    @Transactional
    public AccountView getAccount(long userId) {
        BillingAccountEntity account = accountRepository.findById(userId)
                .orElseGet(() -> accountRepository.save(new BillingAccountEntity(userId, clock.instant())));
        return new AccountView(userId, account.getAvailableBalance(), account.getFrozenBalance());
    }

    @Transactional
    public void reserve(long userId, long taskId, String traceId, BigDecimal requestedAmount) {
        reserve(userId, taskId, traceId, requestedAmount, BIZ_TYPE);
    }

    @Transactional
    public void reserve(
            long userId, long bizId, String traceId, BigDecimal requestedAmount, String bizType) {
        BigDecimal amount = money(requestedAmount);
        Instant now = clock.instant();
        BillingAccountEntity account = lockOrCreateAccount(userId, now);
        if (balanceLogRepository.existsByTraceIdAndChangeType(traceId, FREEZE)) {
            return;
        }
        if (account.getAvailableBalance().compareTo(amount) < 0) {
            throw new ConflictException("INSUFFICIENT_BALANCE", "Insufficient balance.");
        }
        BigDecimal availableBefore = account.getAvailableBalance();
        BigDecimal frozenBefore = account.getFrozenBalance();
        account.applyHold(amount, now);
        accountRepository.save(account);
        balanceLogRepository.save(new BalanceLogEntity(
                userId,
                traceId,
                FREEZE,
                amount,
                availableBefore,
                account.getAvailableBalance(),
                frozenBefore,
                account.getFrozenBalance(),
                bizType,
                bizId,
                now));
    }

    @Transactional
    public void settle(
            long userId,
            long taskId,
            String traceId,
            BigDecimal requestedFrozenAmount,
            BigDecimal requestedActualCost) {
        settle(userId, taskId, traceId, requestedFrozenAmount, requestedActualCost, BIZ_TYPE);
    }

    @Transactional
    public void settle(
            long userId,
            long bizId,
            String traceId,
            BigDecimal requestedFrozenAmount,
            BigDecimal requestedActualCost,
            String bizType) {
        BigDecimal frozenAmount = money(requestedFrozenAmount);
        BigDecimal actualCost = money(requestedActualCost);
        Instant now = clock.instant();
        BillingAccountEntity account = lockExistingAccount(userId);
        if (balanceLogRepository.existsByTraceIdAndChangeType(traceId, SETTLE)) {
            return;
        }
        if (account.getFrozenBalance().compareTo(frozenAmount) < 0) {
            throw new ConflictException("BILLING_HOLD_MISMATCH", "Frozen balance does not cover this settlement.");
        }
        if (actualCost.compareTo(frozenAmount.add(account.getAvailableBalance())) > 0) {
            throw new ConflictException("INSUFFICIENT_BALANCE", "Insufficient balance for settlement.");
        }
        BigDecimal availableBefore = account.getAvailableBalance();
        BigDecimal frozenBefore = account.getFrozenBalance();
        account.applySettlement(frozenAmount, actualCost, now);
        accountRepository.save(account);
        balanceLogRepository.save(new BalanceLogEntity(
                userId,
                traceId,
                SETTLE,
                actualCost,
                availableBefore,
                account.getAvailableBalance(),
                frozenBefore,
                account.getFrozenBalance(),
                bizType,
                bizId,
                now));
    }

    @Transactional
    public void refund(long userId, long taskId, String traceId, BigDecimal requestedFrozenAmount) {
        refund(userId, taskId, traceId, requestedFrozenAmount, BIZ_TYPE);
    }

    @Transactional
    public void refund(
            long userId, long bizId, String traceId, BigDecimal requestedFrozenAmount, String bizType) {
        refundUnlocked(userId, bizId, traceId, requestedFrozenAmount, bizType, null, null);
    }

    @Transactional
    public void refundAudited(
            long userId,
            long bizId,
            String traceId,
            BigDecimal requestedFrozenAmount,
            String bizType,
            String reason,
            long operatorUserId) {
        refundUnlocked(userId, bizId, traceId, requestedFrozenAmount, bizType, reason, operatorUserId);
    }

    @Transactional
    public void refundSettled(
            long userId,
            long bizId,
            String traceId,
            BigDecimal requestedAmount,
            String bizType,
            String reason,
            long operatorUserId) {
        BigDecimal amount = money(requestedAmount);
        if (amount.signum() == 0) {
            throw new ValidationException("INVALID_AMOUNT", "Refund amount must be positive.");
        }
        Instant now = clock.instant();
        BillingAccountEntity account = lockExistingAccount(userId);
        if (balanceLogRepository.existsByTraceIdAndChangeType(traceId, REFUND)) {
            return;
        }
        BigDecimal availableBefore = account.getAvailableBalance();
        BigDecimal frozenBefore = account.getFrozenBalance();
        account.applySettledRefund(amount, now);
        accountRepository.save(account);
        balanceLogRepository.save(new BalanceLogEntity(
                userId,
                traceId,
                REFUND,
                amount,
                availableBefore,
                account.getAvailableBalance(),
                frozenBefore,
                account.getFrozenBalance(),
                bizType,
                bizId,
                now,
                reason,
                operatorUserId));
    }

    private void refundUnlocked(
            long userId,
            long bizId,
            String traceId,
            BigDecimal requestedFrozenAmount,
            String bizType,
            String reason,
            Long operatorUserId) {
        BigDecimal frozenAmount = money(requestedFrozenAmount);
        Instant now = clock.instant();
        BillingAccountEntity account = lockExistingAccount(userId);
        if (balanceLogRepository.existsByTraceIdAndChangeType(traceId, REFUND)) {
            return;
        }
        if (account.getFrozenBalance().compareTo(frozenAmount) < 0) {
            throw new ConflictException("BILLING_HOLD_MISMATCH", "Frozen balance does not cover this refund.");
        }
        BigDecimal availableBefore = account.getAvailableBalance();
        BigDecimal frozenBefore = account.getFrozenBalance();
        account.applyRefund(frozenAmount, now);
        accountRepository.save(account);
        balanceLogRepository.save(new BalanceLogEntity(
                userId,
                traceId,
                REFUND,
                frozenAmount,
                availableBefore,
                account.getAvailableBalance(),
                frozenBefore,
                account.getFrozenBalance(),
                bizType,
                bizId,
                now,
                reason,
                operatorUserId));
    }

    @Transactional(readOnly = true)
    public PageResult<LedgerEntryView> ledger(long userId, int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
        Page<BalanceLogEntity> logs = balanceLogRepository.findByUserIdOrderByIdDesc(
                userId, PageRequest.of(page, size));
        List<LedgerEntryView> items = logs.stream()
                .map(BillingService::toLedgerEntry)
                .toList();
        return new PageResult<>(items, page, size, logs.getTotalElements());
    }

    private BillingAccountEntity lockOrCreateAccount(long userId, Instant now) {
        return accountRepository.findForUpdate(userId)
                .orElseGet(() -> accountRepository.saveAndFlush(new BillingAccountEntity(userId, now)));
    }

    private BillingAccountEntity lockExistingAccount(long userId) {
        return accountRepository.findForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("BILLING_ACCOUNT_NOT_FOUND", "Billing account was not found."));
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(4);
        }
        if (value.signum() < 0) {
            throw new ValidationException("INVALID_AMOUNT", "Amount must not be negative.");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    static LedgerEntryView toLedgerEntry(BalanceLogEntity log) {
        return new LedgerEntryView(
                log.getId(),
                log.getUserId(),
                log.getTraceId(),
                log.getChangeType(),
                log.getAmount(),
                log.getAvailableBefore(),
                log.getAvailableAfter(),
                log.getFrozenBefore(),
                log.getFrozenAfter(),
                log.getBizType(),
                log.getBizId(),
                log.getReason(),
                log.getOperatorUserId(),
                log.getCreatedAt());
    }
}
