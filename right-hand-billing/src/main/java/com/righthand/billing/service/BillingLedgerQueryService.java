package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BalanceLogEntity;
import com.righthand.billing.infrastructure.persistence.BalanceLogRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
public class BillingLedgerQueryService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4);

    private final BalanceLogRepository balanceLogRepository;

    public BillingLedgerQueryService(BalanceLogRepository balanceLogRepository) {
        this.balanceLogRepository = balanceLogRepository;
    }

    @Transactional(readOnly = true)
    public PageResult<LedgerEntryView> ledger(
            long userId, BillingLedgerFilter filter, int page, int size) {
        return search(userId, filter, page, size);
    }

    @Transactional(readOnly = true)
    public PageResult<LedgerEntryView> ledgerForAdmin(
            Long userId, BillingLedgerFilter filter, int page, int size) {
        return search(userId, filter, page, size);
    }

    @Transactional(readOnly = true)
    public PageResult<CreditConsumeView> creditConsume(
            long userId, String bizType, Instant from, Instant to, int page, int size) {
        validatePage(page, size);
        BillingLedgerFilter filter = normalize(new BillingLedgerFilter(bizType, null, from, to));
        List<BalanceLogEntity> logs = balanceLogRepository.findAll(
                specification(userId, filter), Sort.by(Sort.Direction.ASC, "id"));
        Map<BusinessKey, ConsumeAccumulator> grouped = new LinkedHashMap<>();
        for (BalanceLogEntity log : logs) {
            grouped.computeIfAbsent(
                            new BusinessKey(log.getBizType(), log.getBizId()),
                            key -> new ConsumeAccumulator(log.getUserId(), key.bizType(), key.bizId()))
                    .add(log);
        }
        List<CreditConsumeView> views = grouped.values().stream()
                .sorted(Comparator.comparingLong((ConsumeAccumulator accumulator) -> accumulator.latestId).reversed())
                .map(ConsumeAccumulator::toView)
                .toList();
        long start = (long) page * size;
        List<CreditConsumeView> items = start >= views.size()
                ? List.of()
                : views.subList((int) start, Math.min((int) start + size, views.size()));
        return new PageResult<>(items, page, size, views.size());
    }

    private PageResult<LedgerEntryView> search(
            Long userId, BillingLedgerFilter filter, int page, int size) {
        validatePage(page, size);
        BillingLedgerFilter normalized = normalize(filter);
        Page<BalanceLogEntity> result = balanceLogRepository.findAll(
                specification(userId, normalized),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(BillingService::toLedgerEntry).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private static BillingLedgerFilter normalize(BillingLedgerFilter filter) {
        BillingLedgerFilter value = filter == null ? BillingLedgerFilter.none() : filter;
        if (value.from() != null && value.to() != null && value.from().isAfter(value.to())) {
            throw new ValidationException("INVALID_TIME_RANGE", "from must not be after to.");
        }
        String changeType = StringUtils.hasText(value.changeType())
                ? value.changeType().trim().toUpperCase(Locale.ROOT)
                : null;
        return new BillingLedgerFilter(
                StringUtils.hasText(value.bizType()) ? value.bizType().trim() : null,
                changeType,
                value.from(),
                value.to());
    }

    private static Specification<BalanceLogEntity> specification(Long userId, BillingLedgerFilter filter) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) {
                predicates.add(criteriaBuilder.equal(root.get("userId"), userId));
            }
            if (filter.bizType() != null) {
                predicates.add(criteriaBuilder.equal(root.get("bizType"), filter.bizType()));
            }
            if (filter.changeType() != null) {
                predicates.add(criteriaBuilder.equal(root.get("changeType"), filter.changeType()));
            }
            if (filter.from() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("createdAt"), filter.to()));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private record BusinessKey(String bizType, long bizId) {
    }

    private static final class ConsumeAccumulator {
        private final long userId;
        private final String bizType;
        private final long bizId;
        private final Set<String> traceIds = new LinkedHashSet<>();
        private int entryCount;
        private BigDecimal frozenAmount = ZERO;
        private BigDecimal settledAmount = ZERO;
        private BigDecimal refundedAmount = ZERO;
        private BigDecimal adjustedAmount = ZERO;
        private BigDecimal netChangeAmount = ZERO;
        private Instant firstAt;
        private Instant lastAt;
        private long latestId;
        private String latestTraceId;

        private ConsumeAccumulator(long userId, String bizType, long bizId) {
            this.userId = userId;
            this.bizType = bizType;
            this.bizId = bizId;
        }

        private void add(BalanceLogEntity log) {
            entryCount++;
            traceIds.add(log.getTraceId());
            latestId = log.getId();
            latestTraceId = log.getTraceId();
            if (firstAt == null) {
                firstAt = log.getCreatedAt();
            }
            lastAt = log.getCreatedAt();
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

        private CreditConsumeView toView() {
            return new CreditConsumeView(
                    userId,
                    bizType,
                    bizId,
                    latestTraceId,
                    List.copyOf(traceIds),
                    entryCount,
                    frozenAmount,
                    settledAmount,
                    refundedAmount,
                    adjustedAmount,
                    netChangeAmount,
                    netChangeAmount.negate(),
                    firstAt,
                    lastAt);
        }
    }
}
