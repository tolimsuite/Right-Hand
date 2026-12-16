package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BillingPriceMultiplierEntity;
import com.righthand.billing.infrastructure.persistence.BillingPriceMultiplierRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class BillingPricingService {
    public static final String SCOPE_GLOBAL = "GLOBAL";
    public static final String SCOPE_CAPABILITY = "CAPABILITY";
    public static final String SCOPE_MODEL = "MODEL";
    public static final String DEFAULT_SCOPE = "DEFAULT";
    private static final Set<String> SCOPE_TYPES = Set.of(SCOPE_GLOBAL, SCOPE_CAPABILITY, SCOPE_MODEL);
    private static final BigDecimal DEFAULT_MULTIPLIER = new BigDecimal("1.0000");
    private static final BigDecimal MAX_MULTIPLIER = new BigDecimal("100000");
    private static final int MAX_PAGE_SIZE = 100;

    private final BillingPriceMultiplierRepository multiplierRepository;
    private final Clock clock;

    public BillingPricingService(BillingPriceMultiplierRepository multiplierRepository, Clock clock) {
        this.multiplierRepository = multiplierRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EffectiveMultiplierView resolveEffective(String capability, String modelCode, Instant at) {
        Instant evaluatedAt = at == null ? clock.instant() : at;
        String capabilityValue = capability == null ? "" : capability.trim();
        String modelValue = modelCode == null ? "" : modelCode.trim();
        List<BillingPriceMultiplierEntity> candidates =
                multiplierRepository.findEffectiveCandidates(evaluatedAt, capabilityValue, modelValue);
        Comparator<BillingPriceMultiplierEntity> ranking = Comparator
                .comparingInt((BillingPriceMultiplierEntity rule) -> specificity(rule.getScopeType()))
                .thenComparingInt(BillingPriceMultiplierEntity::getPriority)
                .thenComparing(BillingPriceMultiplierEntity::getEffectiveFrom)
                .thenComparing(rule -> rule.getId() == null ? 0L : rule.getId());
        BillingPriceMultiplierEntity chosen = candidates.stream().max(ranking).orElse(null);
        if (chosen == null) {
            return new EffectiveMultiplierView(DEFAULT_MULTIPLIER, null, DEFAULT_SCOPE, "");
        }
        return new EffectiveMultiplierView(
                chosen.getMultiplier(), chosen.getId(), chosen.getScopeType(), chosen.getScopeValue());
    }

    @Transactional(readOnly = true)
    public BillingPriceMultiplierView get(long multiplierId) {
        return toView(find(multiplierId));
    }

    @Transactional(readOnly = true)
    public PageResult<BillingPriceMultiplierView> list(
            String scopeType, String scopeValue, Boolean enabled, int page, int size) {
        validatePage(page, size);
        String normalizedType = StringUtils.hasText(scopeType)
                ? normalizeScopeType(scopeType)
                : null;
        String normalizedValue = StringUtils.hasText(scopeValue) ? scopeValue.trim() : null;
        Specification<BillingPriceMultiplierEntity> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (normalizedType != null) {
                predicates.add(criteriaBuilder.equal(root.get("scopeType"), normalizedType));
            }
            if (normalizedValue != null) {
                predicates.add(criteriaBuilder.equal(root.get("scopeValue"), normalizedValue));
            }
            if (enabled != null) {
                predicates.add(criteriaBuilder.equal(root.get("enabled"), enabled));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
        Page<BillingPriceMultiplierEntity> result = multiplierRepository.findAll(
                specification, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(this::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional
    public BillingPriceMultiplierView create(long operatorUserId, SaveBillingMultiplierCommand command) {
        Instant now = clock.instant();
        NormalizedRule rule = normalize(command, now);
        if (multiplierRepository.existsByScopeTypeAndScopeValueAndEffectiveFrom(
                rule.scopeType(), rule.scopeValue(), rule.effectiveFrom())) {
            throw new ConflictException(
                    "BILLING_MULTIPLIER_CONFLICT",
                    "A price multiplier with the same scope and effective start already exists.");
        }
        BillingPriceMultiplierEntity saved = multiplierRepository.save(new BillingPriceMultiplierEntity(
                rule.scopeType(),
                rule.scopeValue(),
                rule.multiplier(),
                rule.effectiveFrom(),
                rule.effectiveTo(),
                rule.priority(),
                rule.enabled(),
                rule.description(),
                operatorUserId,
                now));
        return toView(saved);
    }

    @Transactional
    public BillingPriceMultiplierView update(long multiplierId, SaveBillingMultiplierCommand command) {
        BillingPriceMultiplierEntity existing = find(multiplierId);
        Instant now = clock.instant();
        NormalizedRule rule = normalize(command, now);
        if (multiplierRepository.existsByScopeTypeAndScopeValueAndEffectiveFromAndIdNot(
                rule.scopeType(), rule.scopeValue(), rule.effectiveFrom(), multiplierId)) {
            throw new ConflictException(
                    "BILLING_MULTIPLIER_CONFLICT",
                    "A price multiplier with the same scope and effective start already exists.");
        }
        existing.update(
                rule.scopeType(),
                rule.scopeValue(),
                rule.multiplier(),
                rule.effectiveFrom(),
                rule.effectiveTo(),
                rule.priority(),
                rule.enabled(),
                rule.description(),
                now);
        return toView(multiplierRepository.save(existing));
    }

    @Transactional
    public void delete(long multiplierId) {
        BillingPriceMultiplierEntity existing = find(multiplierId);
        multiplierRepository.delete(existing);
    }

    private BillingPriceMultiplierEntity find(long multiplierId) {
        return multiplierRepository.findById(multiplierId)
                .orElseThrow(() -> new NotFoundException(
                        "BILLING_MULTIPLIER_NOT_FOUND", "Price multiplier was not found."));
    }

    private NormalizedRule normalize(SaveBillingMultiplierCommand command, Instant now) {
        String scopeType = normalizeScopeType(command.scopeType());
        String scopeValue = normalizeScopeValue(scopeType, command.scopeValue());
        BigDecimal multiplier = command.multiplier();
        if (multiplier == null || multiplier.signum() <= 0 || multiplier.compareTo(MAX_MULTIPLIER) > 0) {
            throw new ValidationException(
                    "INVALID_MULTIPLIER", "Multiplier must be greater than 0 and at most 100000.");
        }
        BigDecimal scaledMultiplier = multiplier.setScale(4, RoundingMode.HALF_UP);
        Instant effectiveFrom = command.effectiveFrom() == null ? now : command.effectiveFrom();
        if (command.effectiveTo() != null && !command.effectiveTo().isAfter(effectiveFrom)) {
            throw new ValidationException(
                    "INVALID_MULTIPLIER_WINDOW", "effectiveTo must be after effectiveFrom.");
        }
        int priority = command.priority() == null ? 100 : command.priority();
        boolean enabled = command.enabled() == null || command.enabled();
        String description = StringUtils.hasText(command.description()) ? command.description().trim() : null;
        return new NormalizedRule(
                scopeType,
                scopeValue,
                scaledMultiplier,
                effectiveFrom,
                command.effectiveTo(),
                priority,
                enabled,
                description);
    }

    private static String normalizeScopeType(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new ValidationException("INVALID_MULTIPLIER_SCOPE", "scopeType is required.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!SCOPE_TYPES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_MULTIPLIER_SCOPE", "scopeType must be GLOBAL, CAPABILITY or MODEL.");
        }
        return normalized;
    }

    private static String normalizeScopeValue(String scopeType, String raw) {
        if (SCOPE_GLOBAL.equals(scopeType)) {
            if (StringUtils.hasText(raw) && !"*".equals(raw.trim())) {
                throw new ValidationException(
                        "INVALID_MULTIPLIER_SCOPE", "GLOBAL multipliers must not name a scope value.");
            }
            return "";
        }
        if (!StringUtils.hasText(raw)) {
            throw new ValidationException(
                    "INVALID_MULTIPLIER_SCOPE", "scopeValue is required for CAPABILITY and MODEL multipliers.");
        }
        return raw.trim();
    }

    private static int specificity(String scopeType) {
        return switch (scopeType) {
            case SCOPE_MODEL -> 3;
            case SCOPE_CAPABILITY -> 2;
            case SCOPE_GLOBAL -> 1;
            default -> 0;
        };
    }

    private BillingPriceMultiplierView toView(BillingPriceMultiplierEntity entity) {
        return new BillingPriceMultiplierView(
                entity.getId(),
                entity.getScopeType(),
                entity.getScopeValue(),
                entity.getMultiplier(),
                entity.getEffectiveFrom(),
                entity.getEffectiveTo(),
                entity.getPriority(),
                entity.isEnabled(),
                entity.getDescription(),
                entity.getCreatedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.isEffectiveAt(clock.instant()));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private record NormalizedRule(
            String scopeType,
            String scopeValue,
            BigDecimal multiplier,
            Instant effectiveFrom,
            Instant effectiveTo,
            int priority,
            boolean enabled,
            String description) {
    }
}
