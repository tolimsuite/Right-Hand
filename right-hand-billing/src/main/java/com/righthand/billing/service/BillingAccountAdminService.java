package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BalanceLogEntity;
import com.righthand.billing.infrastructure.persistence.BalanceLogRepository;
import com.righthand.billing.infrastructure.persistence.BillingAccountEntity;
import com.righthand.billing.infrastructure.persistence.BillingAccountRepository;
import com.righthand.billing.infrastructure.persistence.BillingAdjustmentRepository;
import com.righthand.billing.infrastructure.persistence.BillingQuoteRepository;
import com.righthand.billing.infrastructure.persistence.BillingRefundRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingAccountAdminService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4);

    private final BillingAccountRepository accountRepository;
    private final BalanceLogRepository balanceLogRepository;
    private final BillingQuoteRepository quoteRepository;
    private final BillingAdjustmentRepository adjustmentRepository;
    private final BillingRefundRepository refundRepository;
    private final Clock clock;

    public BillingAccountAdminService(
            BillingAccountRepository accountRepository,
            BalanceLogRepository balanceLogRepository,
            BillingQuoteRepository quoteRepository,
            BillingAdjustmentRepository adjustmentRepository,
            BillingRefundRepository refundRepository,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.balanceLogRepository = balanceLogRepository;
        this.quoteRepository = quoteRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.refundRepository = refundRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<BillingAccountAdminView> listAccounts(Long userId, int page, int size) {
        validatePage(page, size);
        if (userId != null) {
            Optional<BillingAccountEntity> account = accountRepository.findById(userId);
            if (account.isEmpty() || page > 0) {
                return new PageResult<>(List.of(), page, size, account.isPresent() ? 1 : 0);
            }
            return new PageResult<>(List.of(toView(account.get())), page, size, 1);
        }
        Page<BillingAccountEntity> result = accountRepository.findAllByOrderByUserIdAsc(
                PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(BillingAccountAdminService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BillingAccountDetailView getAccount(long userId) {
        BillingAccountEntity account = accountRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException(
                        "BILLING_ACCOUNT_NOT_FOUND", "Billing account was not found."));
        List<BalanceLogEntity> logs = balanceLogRepository.findAllByUserIdOrderByIdDesc(userId);
        BigDecimal frozenAmount = ZERO;
        BigDecimal settledAmount = ZERO;
        BigDecimal refundedAmount = ZERO;
        BigDecimal adjustedAmount = ZERO;
        BigDecimal netChangeAmount = ZERO;
        Instant firstLedgerAt = null;
        Instant lastLedgerAt = null;
        for (BalanceLogEntity log : logs) {
            if (firstLedgerAt == null) {
                firstLedgerAt = log.getCreatedAt();
            }
            lastLedgerAt = log.getCreatedAt();
            switch (log.getChangeType()) {
                case "FREEZE" -> frozenAmount = frozenAmount.add(log.getAmount());
                case "SETTLE" -> settledAmount = settledAmount.add(log.getAmount());
                case "REFUND" -> refundedAmount = refundedAmount.add(log.getAmount());
                case "ADJUST" -> adjustedAmount = adjustedAmount
                        .add(log.getAvailableAfter().subtract(log.getAvailableBefore()));
                default -> {
                }
            }
            netChangeAmount = netChangeAmount
                    .add(log.getAvailableAfter().subtract(log.getAvailableBefore()));
        }
        return new BillingAccountDetailView(
                toView(account),
                logs.size(),
                quoteRepository.countByUserId(userId),
                adjustmentRepository.countByUserId(userId),
                refundRepository.countByUserId(userId),
                frozenAmount,
                settledAmount,
                refundedAmount,
                adjustedAmount,
                netChangeAmount.negate(),
                firstLedgerAt,
                lastLedgerAt);
    }

    @Transactional(readOnly = true)
    public BillingAccountSummaryView summary() {
        BigDecimal available = accountRepository.sumAvailableBalance();
        BigDecimal frozen = accountRepository.sumFrozenBalance();
        BigDecimal totalAvailable = available == null ? ZERO : available.setScale(4);
        BigDecimal totalFrozen = frozen == null ? ZERO : frozen.setScale(4);
        return new BillingAccountSummaryView(
                accountRepository.countAllAccounts(),
                totalAvailable,
                totalFrozen,
                totalAvailable.add(totalFrozen),
                accountRepository.countPositiveBalanceAccounts(),
                accountRepository.countFrozenAccounts(),
                clock.instant());
    }

    private static BillingAccountAdminView toView(BillingAccountEntity account) {
        return new BillingAccountAdminView(
                account.getUserId(),
                account.getAvailableBalance(),
                account.getFrozenBalance(),
                account.getAvailableBalance().add(account.getFrozenBalance()),
                account.getVersion(),
                account.getCreatedAt(),
                account.getUpdatedAt());
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }
}
