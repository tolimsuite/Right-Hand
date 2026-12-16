package com.righthand.compute.service;

import com.righthand.communal.page.PageResult;
import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import com.righthand.compute.domain.ComputeReservationState;
import com.righthand.compute.infrastructure.persistence.ComputeNodeEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeRepository;
import com.righthand.compute.infrastructure.persistence.ComputeQueueEntity;
import com.righthand.compute.infrastructure.persistence.ComputeQueueRepository;
import com.righthand.compute.infrastructure.persistence.ComputeReservationEntity;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComputeReservationService {
    private static final Set<ComputeReservationState> CANCELLABLE_STATES =
            EnumSet.of(ComputeReservationState.PENDING, ComputeReservationState.RESERVED);

    private final ComputeReservationRepository reservationRepository;
    private final ComputeNodeRepository nodeRepository;
    private final ComputeQueueRepository queueRepository;
    private final Clock clock;

    public ComputeReservationService(
            ComputeReservationRepository reservationRepository,
            ComputeNodeRepository nodeRepository,
            ComputeQueueRepository queueRepository,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.nodeRepository = nodeRepository;
        this.queueRepository = queueRepository;
        this.clock = clock;
    }

    @Transactional
    public ComputeReservationView create(CreateComputeReservationCommand command, long actorUserId) {
        String requestKey = ComputeNodeRules.requireRequestKey(command.requestKey(), "requestKey");
        String taskKey = ComputeNodeRules.requireRequestKey(command.taskKey(), "taskKey");
        String projectKey = ComputeNodeRules.requireRequestKey(command.projectKey(), "projectKey");
        String poolCode = ComputeNodeRules.requireToken(command.poolCode(), "poolCode");
        String engine = ComputeNodeRules.requireToken(command.engine(), "engine");
        String taskKind = ComputeNodeRules.requireToken(command.taskKind(), "taskKind");
        if (command.cpuMillis() <= 0 || command.memoryBytes() <= 0 || command.scratchBytes() <= 0) {
            throw new ValidationException("INVALID_COMPUTE_CAPACITY", "Reservation budgets must be positive.");
        }
        Optional<ComputeReservationEntity> existing = reservationRepository.findByRequestKey(requestKey);
        if (existing.isPresent()) {
            ComputeReservationEntity reservation = existing.get();
            if (!matches(reservation, taskKey, projectKey, poolCode, engine, taskKind, command)) {
                throw new ConflictException(
                        "COMPUTE_RESERVATION_REQUEST_CONFLICT",
                        "The reservation request key was already used with different parameters.");
            }
            return toView(reservation);
        }
        List<ComputeNodeEntity> candidates = eligibleCandidates(poolCode, engine, taskKind);
        if (candidates.isEmpty()) {
            throw new ConflictException(
                    "COMPUTE_CAPACITY_UNAVAILABLE",
                    "No active online compute node provides the requested pool and capability.");
        }
        if (candidates.stream().noneMatch(node -> withinNodeBudget(node, command))) {
            throw new ValidationException(
                    "COMPUTE_RESOURCE_BUDGET_EXCEEDED",
                    "Requested resources exceed every eligible compute node's capacity.");
        }
        Instant now = clock.instant();
        for (ComputeNodeEntity candidate : candidates) {
            Optional<ComputeNodeEntity> locked = nodeRepository.findByIdForUpdate(candidate.getId());
            if (locked.isEmpty() || !isEligible(locked.get(), poolCode, engine, taskKind)) {
                continue;
            }
            if (hasCapacity(
                    locked.get(), command.cpuMillis(), command.memoryBytes(), command.scratchBytes())) {
                ComputeReservationEntity reservation = new ComputeReservationEntity(
                        requestKey,
                        taskKey,
                        projectKey,
                        poolCode,
                        engine,
                        taskKind,
                        command.cpuMillis(),
                        command.memoryBytes(),
                        command.scratchBytes(),
                        actorUserId,
                        now);
                reservation.markReserved(locked.get().getId(), now);
                reservationRepository.save(reservation);
                return toView(reservation);
            }
        }
        ComputeReservationEntity pending = new ComputeReservationEntity(
                requestKey,
                taskKey,
                projectKey,
                poolCode,
                engine,
                taskKind,
                command.cpuMillis(),
                command.memoryBytes(),
                command.scratchBytes(),
                actorUserId,
                now);
        reservationRepository.save(pending);
        queueRepository.save(new ComputeQueueEntity(pending.getId(), poolCode, engine, taskKind, now));
        return toView(pending);
    }

    @Transactional(readOnly = true)
    public PageResult<ComputeReservationView> list(
            String stateFilter,
            String poolCode,
            String engine,
            String taskKind,
            String taskKey,
            Long nodeId,
            int page,
            int size) {
        ComputeNodeRules.validatePage(page, size);
        ComputeReservationState state = parseStateFilter(stateFilter);
        String normalizedPool = ComputeNodeRules.normalizePoolFilter(poolCode);
        String normalizedEngine = ComputeNodeRules.normalizePoolFilter(engine);
        String normalizedTaskKind = ComputeNodeRules.normalizePoolFilter(taskKind);
        String normalizedTaskKey = ComputeNodeRules.normalizePoolFilter(taskKey);
        Specification<ComputeReservationEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (state != null) {
                predicates.add(builder.equal(root.get("state"), state));
            }
            if (normalizedPool != null) {
                predicates.add(builder.equal(root.get("poolCode"), normalizedPool));
            }
            if (normalizedEngine != null) {
                predicates.add(builder.equal(root.get("engine"), normalizedEngine));
            }
            if (normalizedTaskKind != null) {
                predicates.add(builder.equal(root.get("taskKind"), normalizedTaskKind));
            }
            if (normalizedTaskKey != null) {
                predicates.add(builder.equal(root.get("taskKey"), normalizedTaskKey));
            }
            if (nodeId != null) {
                predicates.add(builder.equal(root.get("nodeId"), nodeId));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        Page<ComputeReservationEntity> result = reservationRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResult<>(
                result.getContent().stream().map(this::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ComputeReservationView get(long reservationId) {
        return toView(requireReservation(reservationId));
    }

    @Transactional
    public ComputeReservationView cancel(long reservationId, long actorUserId) {
        ComputeReservationEntity reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NotFoundException(
                        "COMPUTE_RESERVATION_NOT_FOUND", "Compute reservation was not found."));
        if (!CANCELLABLE_STATES.contains(reservation.getState())) {
            throw new ConflictException(
                    "COMPUTE_RESERVATION_STATE_CONFLICT",
                    "Only pending or reserved compute reservations can be cancelled.");
        }
        boolean wasReserved = reservation.getState() == ComputeReservationState.RESERVED;
        queueRepository.findByReservationId(reservationId).ifPresent(queueRepository::delete);
        reservation.markCancelled(clock.instant());
        if (wasReserved) {
            promoteWaiting(reservation.getPoolCode(), reservation.getEngine(), reservation.getTaskKind());
        }
        return toView(reservation);
    }

    @Transactional
    public ComputeReservationView complete(long reservationId, long actorUserId) {
        ComputeReservationEntity reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NotFoundException(
                        "COMPUTE_RESERVATION_NOT_FOUND", "Compute reservation was not found."));
        if (reservation.getState() != ComputeReservationState.RESERVED) {
            throw new ConflictException(
                    "COMPUTE_RESERVATION_STATE_CONFLICT",
                    "Only a reserved compute reservation can be completed.");
        }
        reservation.markCompleted(clock.instant());
        promoteWaiting(reservation.getPoolCode(), reservation.getEngine(), reservation.getTaskKind());
        return toView(reservation);
    }

    @Transactional(readOnly = true)
    public PageResult<ComputeQueueView> listQueue(
            String poolCode, String engine, String taskKind, int page, int size) {
        ComputeNodeRules.validatePage(page, size);
        String normalizedPool = ComputeNodeRules.normalizePoolFilter(poolCode);
        String normalizedEngine = ComputeNodeRules.normalizePoolFilter(engine);
        String normalizedTaskKind = ComputeNodeRules.normalizePoolFilter(taskKind);
        Specification<ComputeQueueEntity> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (normalizedPool != null) {
                predicates.add(builder.equal(root.get("poolCode"), normalizedPool));
            }
            if (normalizedEngine != null) {
                predicates.add(builder.equal(root.get("engine"), normalizedEngine));
            }
            if (normalizedTaskKind != null) {
                predicates.add(builder.equal(root.get("taskKind"), normalizedTaskKind));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        Page<ComputeQueueEntity> result = queueRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("id"))));
        List<Long> reservationIds = result.getContent().stream()
                .map(ComputeQueueEntity::getReservationId)
                .toList();
        Map<Long, ComputeReservationEntity> reservations = reservationRepository.findAllById(reservationIds).stream()
                .collect(Collectors.toMap(ComputeReservationEntity::getId, Function.identity()));
        List<ComputeQueueView> items = result.getContent().stream()
                .map(queue -> toQueueView(queue, reservations.get(queue.getReservationId())))
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    private ComputeQueueView toQueueView(ComputeQueueEntity queue, ComputeReservationEntity reservation) {
        if (reservation == null) {
            throw new IllegalStateException("Compute queue references a missing reservation: " + queue.getId());
        }
        long position = queueRepository.countByPoolCodeAndEngineAndTaskKindAndIdLessThan(
                queue.getPoolCode(), queue.getEngine(), queue.getTaskKind(), queue.getId()) + 1;
        return new ComputeQueueView(
                queue.getId(),
                queue.getReservationId(),
                reservation.getRequestKey(),
                reservation.getTaskKey(),
                queue.getPoolCode(),
                queue.getEngine(),
                queue.getTaskKind(),
                position,
                queue.getCreatedAt());
    }

    private void promoteWaiting(String poolCode, String engine, String taskKind) {
        while (true) {
            Optional<ComputeQueueEntity> next = queueRepository
                    .findFirstByPoolCodeAndEngineAndTaskKindOrderByIdAsc(poolCode, engine, taskKind);
            if (next.isEmpty()) {
                return;
            }
            ComputeQueueEntity queue = next.get();
            Optional<ComputeReservationEntity> waiting = reservationRepository
                    .findByIdForUpdate(queue.getReservationId());
            if (waiting.isEmpty() || waiting.get().getState() != ComputeReservationState.PENDING) {
                queueRepository.delete(queue);
                queueRepository.flush();
                continue;
            }
            ComputeReservationEntity reservation = waiting.get();
            ComputeNodeEntity chosen = null;
            for (ComputeNodeEntity candidate : eligibleCandidates(poolCode, engine, taskKind)) {
                Optional<ComputeNodeEntity> locked = nodeRepository.findByIdForUpdate(candidate.getId());
                if (locked.isPresent() && isEligible(locked.get(), poolCode, engine, taskKind)
                        && hasCapacity(
                                locked.get(),
                                reservation.getCpuMillis(),
                                reservation.getMemoryBytes(),
                                reservation.getScratchBytes())) {
                    chosen = locked.get();
                    break;
                }
            }
            if (chosen == null) {
                return;
            }
            reservation.markReserved(chosen.getId(), clock.instant());
            reservationRepository.save(reservation);
            queueRepository.delete(queue);
            queueRepository.flush();
        }
    }

    private ComputeReservationEntity requireReservation(long reservationId) {
        return reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException(
                        "COMPUTE_RESERVATION_NOT_FOUND", "Compute reservation was not found."));
    }

    private List<ComputeNodeEntity> eligibleCandidates(String poolCode, String engine, String taskKind) {
        return nodeRepository.findByStateAndPoolCodeAndDeletedAtIsNullOrderByIdAsc(
                        ComputeNodeState.ACTIVE, poolCode).stream()
                .filter(node -> isEligible(node, poolCode, engine, taskKind))
                .toList();
    }

    private static boolean isEligible(
            ComputeNodeEntity node, String poolCode, String engine, String taskKind) {
        return node.getState() == ComputeNodeState.ACTIVE
                && node.getDeletedAt() == null
                && node.getPoolCode().equals(poolCode)
                && node.getHealthStatus() == ComputeNodeHealthStatus.ONLINE
                && ComputeNodeRules.splitTokens(node.getEngines()).contains(engine)
                && ComputeNodeRules.splitTokens(node.getTaskKinds()).contains(taskKind);
    }

    private static boolean withinNodeBudget(ComputeNodeEntity node, CreateComputeReservationCommand command) {
        return command.cpuMillis() <= node.getCpuMillis()
                && command.memoryBytes() <= node.getMemoryBytes()
                && command.scratchBytes() <= node.getScratchBytes();
    }

    private boolean hasCapacity(ComputeNodeEntity node, long cpuMillis, long memoryBytes, long scratchBytes) {
        List<ComputeReservationEntity> reserved =
                reservationRepository.findByNodeIdAndState(node.getId(), ComputeReservationState.RESERVED);
        if (reserved.size() >= node.getMaxConcurrency()) {
            return false;
        }
        long availableCpu = node.getCpuMillis();
        long availableMemory = node.getMemoryBytes();
        long availableScratch = node.getScratchBytes();
        for (ComputeReservationEntity row : reserved) {
            availableCpu -= row.getCpuMillis();
            availableMemory -= row.getMemoryBytes();
            availableScratch -= row.getScratchBytes();
            if (availableCpu < 0 || availableMemory < 0 || availableScratch < 0) {
                return false;
            }
        }
        return cpuMillis <= availableCpu && memoryBytes <= availableMemory && scratchBytes <= availableScratch;
    }

    private static boolean matches(
            ComputeReservationEntity reservation,
            String taskKey,
            String projectKey,
            String poolCode,
            String engine,
            String taskKind,
            CreateComputeReservationCommand command) {
        return reservation.getTaskKey().equals(taskKey)
                && reservation.getProjectKey().equals(projectKey)
                && reservation.getPoolCode().equals(poolCode)
                && reservation.getEngine().equals(engine)
                && reservation.getTaskKind().equals(taskKind)
                && reservation.getCpuMillis() == command.cpuMillis()
                && reservation.getMemoryBytes() == command.memoryBytes()
                && reservation.getScratchBytes() == command.scratchBytes();
    }

    private static ComputeReservationState parseStateFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ComputeReservationState.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new ValidationException("INVALID_COMPUTE_RESERVATION_STATE", "Unknown reservation state filter.");
        }
    }

    private ComputeReservationView toView(ComputeReservationEntity reservation) {
        Long queuePosition = null;
        if (reservation.getState() == ComputeReservationState.PENDING) {
            queuePosition = queueRepository.findByReservationId(reservation.getId())
                    .map(queue -> queueRepository.countByPoolCodeAndEngineAndTaskKindAndIdLessThan(
                            queue.getPoolCode(), queue.getEngine(), queue.getTaskKind(), queue.getId()) + 1)
                    .orElse(null);
        }
        return new ComputeReservationView(
                reservation.getId(),
                reservation.getRequestKey(),
                reservation.getTaskKey(),
                reservation.getProjectKey(),
                reservation.getPoolCode(),
                reservation.getEngine(),
                reservation.getTaskKind(),
                reservation.getNodeId(),
                reservation.getCpuMillis(),
                reservation.getMemoryBytes(),
                reservation.getScratchBytes(),
                reservation.getState(),
                queuePosition,
                reservation.getCreatedByUserId(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt(),
                reservation.getCompletedAt(),
                reservation.getCancelledAt());
    }
}
