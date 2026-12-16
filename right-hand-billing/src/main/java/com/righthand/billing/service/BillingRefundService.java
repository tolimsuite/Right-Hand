package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BalanceLogEntity;
import com.righthand.billing.infrastructure.persistence.BalanceLogRepository;
import com.righthand.billing.infrastructure.persistence.BillingRefundEntity;
import com.righthand.billing.infrastructure.persistence.BillingRefundRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class BillingRefundService {
    public static final String KIND_HOLD_REFUND = "FAILURE_HOLD_REFUND";
    public static final String KIND_TEXT_REFUND = "TEXT_FAILURE_REFUND";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4);
    private static final int MAX_PAGE_SIZE = 100;

    private final BalanceLogRepository balanceLogRepository;
    private final BillingRefundRepository refundRepository;
    private final BillingService billingService;
    private final Clock clock;

    public BillingRefundService(
            BalanceLogRepository balanceLogRepository,
            BillingRefundRepository refundRepository,
            BillingService billingService,
            Clock clock) {
        this.balanceLogRepository = balanceLogRepository;
        this.refundRepository = refundRepository;
        this.billingService = billingService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FailureRefundPreviewView previewFailureRefund(String bizType, Long bizId, String traceId) {
        List<BalanceLogEntity> rows = loadTarget(bizType, bizId, traceId);
        return preview(rows, false);
    }

    @Transactional
    public FailureRefundResultView refundFailure(
            long operatorUserId,
            String bizType,
            Long bizId,
            String traceId,
            BigDecimal expectedAmount,
            String reason) {
        List<BalanceLogEntity> rows = loadTarget(bizType, bizId, traceId);
        FailureRefundPreviewView preview = preview(rows, false);
        return execute(operatorUserId, rows, preview, expectedAmount, reason);
    }

    @Transactional(readOnly = true)
    public FailureRefundPreviewView previewTextFailureRefund(String traceId) {
        List<BalanceLogEntity> rows = loadTarget(null, null, traceId);
        return preview(rows, true);
    }

    @Transactional
    public FailureRefundResultView refundTextFailure(
            long operatorUserId, String traceId, BigDecimal expectedAmount, String reason) {
        List<BalanceLogEntity> rows = loadTarget(null, null, traceId);
        FailureRefundPreviewView preview = preview(rows, true);
        return execute(operatorUserId, rows, preview, expectedAmount, reason);
    }

    @Transactional(readOnly = true)
    public PageResult<BillingRefundView> list(Long userId, String bizType, int page, int size) {
        validatePage(page, size);
        String normalizedBizType = StringUtils.hasText(bizType) ? bizType.trim() : null;
        Specification<BillingRefundEntity> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) {
                predicates.add(criteriaBuilder.equal(root.get("userId"), userId));
            }
            if (normalizedBizType != null) {
                predicates.add(criteriaBuilder.equal(root.get("bizType"), normalizedBizType));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
        Page<BillingRefundEntity> result = refundRepository.findAll(
                specification, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(BillingRefundService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private FailureRefundResultView execute(
            long operatorUserId,
            List<BalanceLogEntity> rows,
            FailureRefundPreviewView preview,
            BigDecimal expectedAmount,
            String reason) {
        String normalizedReason = normalizeReason(reason);
        if (expectedAmount == null) {
            throw new ValidationException(
                    "INVALID_REFUND_AMOUNT", "expectedAmount is required to confirm the refund.");
        }
        if (preview.eligibleAmount().signum() == 0) {
            throw new ConflictException(
                    "BILLING_REFUND_NOT_ELIGIBLE", "There is no refundable balance for this business.");
        }
        if (expectedAmount.compareTo(preview.eligibleAmount()) != 0) {
            throw new ConflictException(
                    "BILLING_REFUND_AMOUNT_MISMATCH",
                    "expectedAmount does not match the eligible refund amount.");
        }
        BigDecimal totalRefunded = ZERO;
        List<BillingRefundView> refunds = new ArrayList<>();
        Instant now = clock.instant();
        String bizType = rows.get(0).getBizType();
        long bizId = rows.get(0).getBizId();
        long userId = rows.get(0).getUserId();
        for (FailureRefundTracePreviewView trace : preview.traces()) {
            if (trace.eligibleAmount().signum() == 0) {
                continue;
            }
            if (refundRepository.existsBySourceTraceId(trace.traceId())) {
                throw new ConflictException(
                        "BILLING_REFUND_ALREADY_COMPLETED",
                        "A failure refund was already completed for this billing trace.");
            }
            if (KIND_TEXT_REFUND.equals(trace.refundKind())) {
                billingService.refundSettled(
                        trace.userId(),
                        bizId,
                        trace.traceId(),
                        trace.eligibleAmount(),
                        bizType,
                        normalizedReason,
                        operatorUserId);
            } else {
                billingService.refundAudited(
                        trace.userId(),
                        bizId,
                        trace.traceId(),
                        trace.eligibleAmount(),
                        bizType,
                        normalizedReason,
                        operatorUserId);
            }
            BillingRefundEntity saved = refundRepository.save(new BillingRefundEntity(
                    trace.userId(),
                    bizType,
                    bizId,
                    trace.traceId(),
                    trace.traceId(),
                    trace.refundKind(),
                    trace.eligibleAmount(),
                    normalizedReason,
                    operatorUserId,
                    now));
            refunds.add(toView(saved));
            totalRefunded = totalRefunded.add(trace.eligibleAmount());
        }
        return new FailureRefundResultView(userId, bizType, bizId, totalRefunded, refunds);
    }

    private List<BalanceLogEntity> loadTarget(String bizType, Long bizId, String traceId) {
        String normalizedTrace = StringUtils.hasText(traceId) ? traceId.trim() : null;
        String normalizedBizType = StringUtils.hasText(bizType) ? bizType.trim() : null;
        if (normalizedTrace != null) {
            List<BalanceLogEntity> rows = balanceLogRepository.findByTraceIdOrderByIdAsc(normalizedTrace);
            if (rows.isEmpty()) {
                throw new NotFoundException("BILLING_TRACE_NOT_FOUND", "Billing trace was not found.");
            }
            if (normalizedBizType != null
                    && rows.stream().anyMatch(row -> !row.getBizType().equals(normalizedBizType))) {
                throw new ValidationException(
                        "BILLING_REFUND_TARGET_MISMATCH",
                        "traceId does not belong to the supplied bizType.");
            }
            if (bizId != null && rows.stream().anyMatch(row -> row.getBizId() != bizId)) {
                throw new ValidationException(
                        "BILLING_REFUND_TARGET_MISMATCH",
                        "traceId does not belong to the supplied bizId.");
            }
            return rows;
        }
        if (normalizedBizType == null || bizId == null) {
            throw new ValidationException(
                    "BILLING_REFUND_TARGET_REQUIRED",
                    "Provide traceId or both bizType and bizId.");
        }
        List<BalanceLogEntity> rows = balanceLogRepository.findByBizTypeAndBizIdOrderByIdAsc(
                normalizedBizType, bizId);
        if (rows.isEmpty()) {
            throw new NotFoundException("BILLING_BUSINESS_NOT_FOUND", "Billing business was not found.");
        }
        return rows;
    }

    private static FailureRefundPreviewView preview(List<BalanceLogEntity> rows, boolean allowSettled) {
        Map<String, List<BalanceLogEntity>> byTrace = new LinkedHashMap<>();
        for (BalanceLogEntity row : rows) {
            byTrace.computeIfAbsent(row.getTraceId(), key -> new ArrayList<>()).add(row);
        }
        BigDecimal frozen = ZERO;
        BigDecimal settled = ZERO;
        BigDecimal refunded = ZERO;
        BigDecimal outstanding = ZERO;
        BigDecimal netConsumed = ZERO;
        BigDecimal eligible = ZERO;
        Set<String> kinds = new LinkedHashSet<>();
        List<FailureRefundTracePreviewView> traces = new ArrayList<>();
        for (Map.Entry<String, List<BalanceLogEntity>> entry : byTrace.entrySet()) {
            TraceFacts facts = summarize(entry.getKey(), entry.getValue());
            BigDecimal traceEligible;
            String kind;
            if (facts.outstandingFrozenAmount().signum() > 0) {
                traceEligible = facts.outstandingFrozenAmount();
                kind = KIND_HOLD_REFUND;
            } else if (allowSettled && facts.netConsumedAmount().signum() > 0) {
                traceEligible = facts.netConsumedAmount();
                kind = KIND_TEXT_REFUND;
            } else {
                traceEligible = ZERO;
                kind = null;
            }
            frozen = frozen.add(facts.frozenAmount());
            settled = settled.add(facts.settledAmount());
            refunded = refunded.add(facts.refundedAmount());
            outstanding = outstanding.add(facts.outstandingFrozenAmount());
            netConsumed = netConsumed.add(facts.netConsumedAmount());
            eligible = eligible.add(traceEligible);
            if (kind != null) {
                kinds.add(kind);
            }
            traces.add(new FailureRefundTracePreviewView(
                    facts.traceId(),
                    facts.userId(),
                    facts.frozenAmount(),
                    facts.settledAmount(),
                    facts.refundedAmount(),
                    facts.outstandingFrozenAmount(),
                    facts.netConsumedAmount(),
                    traceEligible,
                    kind));
        }
        return new FailureRefundPreviewView(
                rows.get(0).getUserId(),
                rows.get(0).getBizType(),
                rows.get(0).getBizId(),
                frozen,
                settled,
                refunded,
                outstanding,
                netConsumed,
                eligible,
                kinds.size() == 1 ? kinds.iterator().next() : null,
                traces);
    }

    private static TraceFacts summarize(String traceId, List<BalanceLogEntity> rows) {
        BigDecimal frozen = ZERO;
        BigDecimal settled = ZERO;
        BigDecimal refunded = ZERO;
        BigDecimal frozenReleased = ZERO;
        BigDecimal netChange = ZERO;
        for (BalanceLogEntity row : rows) {
            switch (row.getChangeType()) {
                case "FREEZE" -> frozen = frozen.add(row.getAmount());
                case "SETTLE" -> {
                    settled = settled.add(row.getAmount());
                    frozenReleased = frozenReleased
                            .add(row.getFrozenBefore().subtract(row.getFrozenAfter()));
                }
                case "REFUND" -> {
                    refunded = refunded.add(row.getAmount());
                    frozenReleased = frozenReleased
                            .add(row.getFrozenBefore().subtract(row.getFrozenAfter()));
                }
                default -> {
                }
            }
            netChange = netChange.add(row.getAvailableAfter().subtract(row.getAvailableBefore()));
        }
        BigDecimal outstanding = frozen.subtract(frozenReleased);
        if (outstanding.signum() < 0) {
            outstanding = ZERO;
        }
        return new TraceFacts(
                traceId,
                rows.get(0).getUserId(),
                frozen,
                settled,
                refunded,
                outstanding,
                netChange.negate());
    }

    private static String normalizeReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new ValidationException("INVALID_REFUND_REASON", "Reason is required.");
        }
        return reason.trim();
    }

    private static BillingRefundView toView(BillingRefundEntity entity) {
        return new BillingRefundView(
                entity.getId(),
                entity.getUserId(),
                entity.getBizType(),
                entity.getBizId(),
                entity.getSourceTraceId(),
                entity.getRefundTraceId(),
                entity.getKind(),
                entity.getAmount(),
                entity.getReason(),
                entity.getOperatorUserId(),
                entity.getCreatedAt());
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private record TraceFacts(
            String traceId,
            long userId,
            BigDecimal frozenAmount,
            BigDecimal settledAmount,
            BigDecimal refundedAmount,
            BigDecimal outstandingFrozenAmount,
            BigDecimal netConsumedAmount) {
    }
}
