package com.righthand.compute.service;

import com.righthand.communal.page.PageResult;
import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import com.righthand.compute.domain.ComputeReservationState;
import com.righthand.compute.infrastructure.persistence.ComputeNodeEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeRepository;
import com.righthand.compute.infrastructure.persistence.ComputeReservationRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComputeNodeService {
    private static final Set<ComputeNodeState> EDITABLE_STATES =
            EnumSet.of(ComputeNodeState.DRAFT, ComputeNodeState.VERIFIED, ComputeNodeState.INACTIVE);
    private static final Set<ComputeNodeState> DEACTIVATABLE_STATES =
            EnumSet.of(ComputeNodeState.ACTIVE, ComputeNodeState.MAINTENANCE, ComputeNodeState.VERIFIED);
    private static final Set<ComputeReservationState> OUTSTANDING_RESERVATION_STATES =
            EnumSet.of(ComputeReservationState.PENDING, ComputeReservationState.RESERVED);

    private final ComputeNodeRepository nodeRepository;
    private final ComputeReservationRepository reservationRepository;
    private final Clock clock;

    public ComputeNodeService(
            ComputeNodeRepository nodeRepository,
            ComputeReservationRepository reservationRepository,
            Clock clock) {
        this.nodeRepository = nodeRepository;
        this.reservationRepository = reservationRepository;
        this.clock = clock;
    }

    @Transactional
    public ComputeNodeView create(SaveComputeNodeCommand command, long actorUserId) {
        Instant now = clock.instant();
        ComputeNodeConfig config = validatedConfig(command);
        ComputeNodeEntity node = new ComputeNodeEntity(
                config.name(),
                config.description(),
                config.endpoint(),
                config.poolCode(),
                ComputeNodeRules.join(config.engines()),
                ComputeNodeRules.join(config.taskKinds()),
                config.maxConcurrency(),
                config.cpuMillis(),
                config.memoryBytes(),
                config.scratchBytes(),
                actorUserId,
                now);
        return toView(nodeRepository.save(node));
    }

    @Transactional(readOnly = true)
    public PageResult<ComputeNodeView> list(
            String keyword,
            String stateFilter,
            String poolCode,
            String healthStatusFilter,
            int page,
            int size) {
        ComputeNodeRules.validatePage(page, size);
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.strip().toLowerCase(Locale.ROOT);
        if (normalizedKeyword != null && normalizedKeyword.length() > 100) {
            throw new ValidationException("INVALID_COMPUTE_SEARCH", "Keyword must not exceed 100 characters.");
        }
        ComputeNodeState state = parseStateFilter(stateFilter);
        ComputeNodeHealthStatus healthStatus = parseHealthFilter(healthStatusFilter);
        String normalizedPool = ComputeNodeRules.normalizePoolFilter(poolCode);
        Specification<ComputeNodeEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.isNull(root.get("deletedAt")));
            if (state != null) {
                predicates.add(builder.equal(root.get("state"), state));
            }
            if (healthStatus != null) {
                predicates.add(builder.equal(root.get("healthStatus"), healthStatus));
            }
            if (normalizedPool != null) {
                predicates.add(builder.equal(root.get("poolCode"), normalizedPool));
            }
            if (normalizedKeyword != null) {
                predicates.add(builder.like(builder.lower(root.get("name")), "%" + normalizedKeyword + "%"));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        Page<ComputeNodeEntity> result = nodeRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("id"))));
        return new PageResult<>(
                result.getContent().stream().map(ComputeNodeService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ComputeNodeView get(long nodeId) {
        return toView(requireNode(nodeId));
    }

    @Transactional
    public ComputeNodeView update(long nodeId, SaveComputeNodeCommand command, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        requireState(node, EDITABLE_STATES, "Compute node configuration can only change before activation or after deactivation.");
        ComputeNodeConfig config = validatedConfig(command);
        node.applyConfiguration(
                config.name(),
                config.description(),
                config.endpoint(),
                config.poolCode(),
                ComputeNodeRules.join(config.engines()),
                ComputeNodeRules.join(config.taskKinds()),
                config.maxConcurrency(),
                config.cpuMillis(),
                config.memoryBytes(),
                config.scratchBytes(),
                actorUserId,
                clock.instant());
        return toView(node);
    }

    @Transactional
    public ComputeNodeView activate(long nodeId, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        if (node.getState() == ComputeNodeState.ACTIVE) {
            throw new ConflictException("COMPUTE_NODE_STATE_CONFLICT", "Compute node is already active.");
        }
        if (node.getState() != ComputeNodeState.VERIFIED && node.getState() != ComputeNodeState.INACTIVE) {
            throw new ConflictException("COMPUTE_NODE_STATE_CONFLICT", "Only a verified or inactive compute node can be activated.");
        }
        Instant now = clock.instant();
        if (node.getProbeValidUntil() == null) {
            throw new ConflictException("COMPUTE_NODE_PROBE_REQUIRED", "A successful probe is required before activation.");
        }
        if (!node.getProbeValidUntil().isAfter(now)) {
            throw new ConflictException("COMPUTE_NODE_PROBE_EXPIRED", "The latest successful probe has expired. Probe the node again.");
        }
        node.markActive(actorUserId, now);
        return toView(node);
    }

    @Transactional
    public ComputeNodeView changeMaintenance(long nodeId, boolean enabled, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        Instant now = clock.instant();
        if (enabled) {
            requireState(node, EnumSet.of(ComputeNodeState.ACTIVE), "Only an active compute node can enter maintenance.");
            node.markMaintenance(actorUserId, now);
        } else {
            requireState(node, EnumSet.of(ComputeNodeState.MAINTENANCE), "Only a compute node in maintenance can leave maintenance.");
            node.markActive(actorUserId, now);
        }
        return toView(node);
    }

    @Transactional
    public ComputeNodeView deactivate(long nodeId, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        requireState(node, DEACTIVATABLE_STATES, "Compute node cannot be deactivated in its current state.");
        node.markInactive(actorUserId, clock.instant());
        return toView(node);
    }

    @Transactional
    public void delete(long nodeId, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        if (reservationRepository.existsByNodeIdAndStateIn(nodeId, OUTSTANDING_RESERVATION_STATES)) {
            throw new ConflictException(
                    "COMPUTE_NODE_HAS_ACTIVE_RESERVATIONS",
                    "Compute node still has pending or reserved work.");
        }
        if (node.getState() == ComputeNodeState.ACTIVE || node.getState() == ComputeNodeState.MAINTENANCE) {
            throw new ConflictException("COMPUTE_NODE_STATE_CONFLICT", "Deactivate the compute node before deleting it.");
        }
        node.markDeleted(actorUserId, clock.instant());
    }

    ComputeNodeEntity requireNode(long nodeId) {
        return nodeRepository.findByIdAndDeletedAtIsNull(nodeId)
                .orElseThrow(() -> new NotFoundException("COMPUTE_NODE_NOT_FOUND", "Compute node was not found."));
    }

    private static void requireState(ComputeNodeEntity node, Set<ComputeNodeState> allowed, String message) {
        if (!allowed.contains(node.getState())) {
            throw new ConflictException("COMPUTE_NODE_STATE_CONFLICT", message);
        }
    }

    private static ComputeNodeConfig validatedConfig(SaveComputeNodeCommand command) {
        String name = command.name().strip();
        if (name.isEmpty()) {
            throw new ValidationException("INVALID_COMPUTE_NODE_NAME", "Compute node name is required.");
        }
        if (command.maxConcurrency() < 1 || command.maxConcurrency() > 10000) {
            throw new ValidationException("INVALID_COMPUTE_CONCURRENCY", "maxConcurrency must be between 1 and 10000.");
        }
        if (command.cpuMillis() <= 0 || command.memoryBytes() <= 0 || command.scratchBytes() <= 0) {
            throw new ValidationException("INVALID_COMPUTE_CAPACITY", "Compute node capacities must be positive.");
        }
        return new ComputeNodeConfig(
                name,
                ComputeNodeRules.normalizeDescription(command.description()),
                ComputeNodeRules.normalizeEndpoint(command.endpoint()),
                ComputeNodeRules.requireToken(command.poolCode(), "poolCode"),
                ComputeNodeRules.normalizeTokens(command.engines(), "engines"),
                ComputeNodeRules.normalizeTokens(command.taskKinds(), "taskKinds"),
                command.maxConcurrency(),
                command.cpuMillis(),
                command.memoryBytes(),
                command.scratchBytes());
    }

    private static ComputeNodeState parseStateFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ComputeNodeState.valueOf(ComputeNodeRules.upper(value));
        } catch (IllegalArgumentException invalid) {
            throw new ValidationException("INVALID_COMPUTE_NODE_STATE", "Unknown compute node state filter.");
        }
    }

    private static ComputeNodeHealthStatus parseHealthFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ComputeNodeHealthStatus.valueOf(ComputeNodeRules.upper(value));
        } catch (IllegalArgumentException invalid) {
            throw new ValidationException("INVALID_COMPUTE_HEALTH_STATUS", "Unknown compute node health filter.");
        }
    }

    static ComputeNodeView toView(ComputeNodeEntity node) {
        return new ComputeNodeView(
                node.getId(),
                node.getName(),
                node.getDescription(),
                node.getEndpoint(),
                node.getPoolCode(),
                node.getState(),
                node.getHealthStatus(),
                node.getHealthCheckedAt(),
                node.getWorkerId(),
                node.getSecurityMode(),
                ComputeNodeRules.splitTokens(node.getEngines()),
                ComputeNodeRules.splitTokens(node.getTaskKinds()),
                node.getMaxConcurrency(),
                node.getCpuMillis(),
                node.getMemoryBytes(),
                node.getScratchBytes(),
                node.getProbeValidUntil(),
                node.getCreatedByUserId(),
                node.getUpdatedByUserId(),
                node.getCreatedAt(),
                node.getUpdatedAt(),
                node.getDeactivatedAt());
    }

    private record ComputeNodeConfig(
            String name,
            String description,
            String endpoint,
            String poolCode,
            List<String> engines,
            List<String> taskKinds,
            int maxConcurrency,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes) {
    }
}
