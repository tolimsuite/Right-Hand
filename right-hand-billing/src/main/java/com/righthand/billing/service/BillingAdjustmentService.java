package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BalanceLogEntity;
import com.righthand.billing.infrastructure.persistence.BalanceLogRepository;
import com.righthand.billing.infrastructure.persistence.BillingAccountEntity;
import com.righthand.billing.infrastructure.persistence.BillingAccountRepository;
import com.righthand.billing.infrastructure.persistence.BillingAdjustmentEntity;
import com.righthand.billing.infrastructure.persistence.BillingAdjustmentRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class BillingAdjustmentService {
    private static final String CHANGE_TYPE = "ADJUST";
    private static final String BIZ_TYPE = "ADMIN_ADJUSTMENT";
    private static final Set<String> DIRECTIONS = Set.of("ADD", "DEDUCT");
    private static final int MAX_PAGE_SIZE = 100;

    private final BillingAccountRepository accountRepository;
    private final BalanceLogRepository balanceLogRepository;
    private final BillingAdjustmentRepository adjustmentRepository;
    private final IdentityService identityService;
    private final Clock clock;

    public BillingAdjustmentService(
            BillingAccountRepository accountRepository,
            BalanceLogRepository balanceLogRepository,
            BillingAdjustmentRepository adjustmentRepository,
            IdentityService identityService,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.balanceLogRepository = balanceLogRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.identityService = identityService;
        this.clock = clock;
    }

    @Transactional
    public BillingAdjustmentOutcome adjust(
            long operatorUserId,
            long userId,
            String direction,
            BigDecimal amount,
            String reason,
            String idempotencyKey) {
        String normalizedDirection = normalizeDirection(direction);
        BigDecimal normalizedAmount = normalizeAmount(amount);
        String normalizedReason = normalizeReason(reason);
        String normalizedKey = StringUtils.hasText(idempotencyKey) ? idempotencyKey.trim() : null;
        if (normalizedKey != null) {
            Optional<BillingAdjustmentEntity> existing =
                    adjustmentRepository.findByIdempotencyKey(normalizedKey);
            if (existing.isPresent()) {
                return replay(existing.get(), userId, normalizedDirection, normalizedAmount, normalizedReason);
            }
        }
        if (!identityService.userExists(userId)) {
            throw new NotFoundException("BILLING_USER_NOT_FOUND", "Billing user was not found.");
        }
        Instant now = clock.instant();
        BillingAccountEntity account = accountRepository.findForUpdate(userId)
                .orElseGet(() -> accountRepository.saveAndFlush(new BillingAccountEntity(userId, now)));
        if (normalizedKey != null) {
            Optional<BillingAdjustmentEntity> existing =
                    adjustmentRepository.findByIdempotencyKey(normalizedKey);
            if (existing.isPresent()) {
                return replay(existing.get(), userId, normalizedDirection, normalizedAmount, normalizedReason);
            }
        }
        BigDecimal availableBefore = account.getAvailableBalance();
        if ("DEDUCT".equals(normalizedDirection) && availableBefore.compareTo(normalizedAmount) < 0) {
            throw new ConflictException("INSUFFICIENT_BALANCE", "Insufficient balance.");
        }
        BigDecimal delta = "ADD".equals(normalizedDirection)
                ? normalizedAmount
                : normalizedAmount.negate();
        BigDecimal frozenBefore = account.getFrozenBalance();
        account.applyAdjustment(delta, now);
        accountRepository.save(account);
        BigDecimal availableAfter = account.getAvailableBalance();
        String traceId = "adj_" + UUID.randomUUID().toString().replace("-", "");
        BillingAdjustmentEntity adjustment = adjustmentRepository.saveAndFlush(new BillingAdjustmentEntity(
                userId,
                traceId,
                normalizedDirection,
                normalizedAmount,
                normalizedReason,
                operatorUserId,
                normalizedKey,
                availableBefore,
                availableAfter,
                now));
        balanceLogRepository.save(new BalanceLogEntity(
                userId,
                traceId,
                CHANGE_TYPE,
                normalizedAmount,
                availableBefore,
                availableAfter,
                frozenBefore,
                account.getFrozenBalance(),
                BIZ_TYPE,
                adjustment.getId(),
                now,
                normalizedReason,
                operatorUserId));
        return new BillingAdjustmentOutcome(toView(adjustment), true);
    }

    @Transactional(readOnly = true)
    public PageResult<BillingAdjustmentView> list(
            Long userId, Long operatorUserId, int page, int size) {
        validatePage(page, size);
        Specification<BillingAdjustmentEntity> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) {
                predicates.add(criteriaBuilder.equal(root.get("userId"), userId));
            }
            if (operatorUserId != null) {
                predicates.add(criteriaBuilder.equal(root.get("operatorUserId"), operatorUserId));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
        Page<BillingAdjustmentEntity> result = adjustmentRepository.findAll(
                specification, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(BillingAdjustmentService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BillingAdjustmentView get(long adjustmentId) {
        return toView(adjustmentRepository.findById(adjustmentId)
                .orElseThrow(() -> new NotFoundException(
                        "BILLING_ADJUSTMENT_NOT_FOUND", "Billing adjustment was not found.")));
    }

    private BillingAdjustmentOutcome replay(
            BillingAdjustmentEntity existing,
            long userId,
            String direction,
            BigDecimal amount,
            String reason) {
        if (existing.getUserId() != userId
                || !existing.getDirection().equals(direction)
                || existing.getAmount().compareTo(amount) != 0
                || !existing.getReason().equals(reason)) {
            throw new ConflictException(
                    "BILLING_ADJUSTMENT_IDEMPOTENCY_CONFLICT",
                    "The idempotencyKey was already used with a different adjustment request.");
        }
        return new BillingAdjustmentOutcome(toView(existing), false);
    }

    private static String normalizeDirection(String direction) {
        String normalized = direction == null ? "" : direction.trim().toUpperCase(Locale.ROOT);
        if (!DIRECTIONS.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_ADJUSTMENT_DIRECTION", "direction must be ADD or DEDUCT.");
        }
        return normalized;
    }

    private static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("INVALID_AMOUNT", "Amount must be positive.");
        }
        return amount.setScale(4, RoundingMode.HALF_UP);
    }

    private static String normalizeReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new ValidationException("INVALID_ADJUSTMENT_REASON", "Reason is required.");
        }
        return reason.trim();
    }

    private static BillingAdjustmentView toView(BillingAdjustmentEntity adjustment) {
        return new BillingAdjustmentView(
                adjustment.getId(),
                adjustment.getUserId(),
                adjustment.getTraceId(),
                adjustment.getDirection(),
                adjustment.getAmount(),
                adjustment.getReason(),
                adjustment.getOperatorUserId(),
                adjustment.getIdempotencyKey(),
                adjustment.getAvailableBefore(),
                adjustment.getAvailableAfter(),
                adjustment.getCreatedAt());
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
