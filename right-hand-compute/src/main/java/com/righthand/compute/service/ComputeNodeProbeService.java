package com.righthand.compute.service;

import com.righthand.communal.page.PageResult;
import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import com.righthand.compute.infrastructure.persistence.ComputeNodeEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeHealthRecordEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeHealthRecordRepository;
import com.righthand.compute.infrastructure.persistence.ComputeNodeProbeEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeProbeRepository;
import com.righthand.compute.infrastructure.persistence.ComputeNodeRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComputeNodeProbeService {
    private static final Duration PROBE_VALIDITY = Duration.ofHours(24);
    private static final Set<ComputeNodeState> PROBEABLE_STATES =
            EnumSet.of(ComputeNodeState.DRAFT, ComputeNodeState.VERIFIED, ComputeNodeState.INACTIVE);
    private static final Set<ComputeNodeState> HEALTH_RECORDABLE_STATES =
            EnumSet.of(ComputeNodeState.ACTIVE, ComputeNodeState.MAINTENANCE);

    private final ComputeNodeRepository nodeRepository;
    private final ComputeNodeProbeRepository probeRepository;
    private final ComputeNodeHealthRecordRepository healthRecordRepository;
    private final Clock clock;

    public ComputeNodeProbeService(
            ComputeNodeRepository nodeRepository,
            ComputeNodeProbeRepository probeRepository,
            ComputeNodeHealthRecordRepository healthRecordRepository,
            Clock clock) {
        this.nodeRepository = nodeRepository;
        this.probeRepository = probeRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.clock = clock;
    }

    @Transactional
    public ComputeNodeProbeView recordProbe(
            long nodeId, RecordComputeNodeProbeCommand command, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        if (!PROBEABLE_STATES.contains(node.getState())) {
            throw new ConflictException(
                    "COMPUTE_NODE_STATE_CONFLICT",
                    "An active or maintained compute node cannot be probed again.");
        }
        String workerId = ComputeNodeRules.requireToken(command.workerId(), "workerId");
        String securityMode = ComputeNodeRules.requireSecurityMode(command.securityMode());
        List<String> engines = ComputeNodeRules.normalizeTokens(command.engines(), "engines");
        List<String> taskKinds = ComputeNodeRules.normalizeTokens(command.taskKinds(), "taskKinds");
        List<String> configuredEngines = ComputeNodeRules.splitTokens(node.getEngines());
        List<String> configuredTaskKinds = ComputeNodeRules.splitTokens(node.getTaskKinds());
        if (!engines.containsAll(configuredEngines)) {
            throw new ValidationException(
                    "COMPUTE_PROBE_CAPABILITY_MISMATCH",
                    "The probe did not confirm every configured engine.");
        }
        if (!taskKinds.containsAll(configuredTaskKinds)) {
            throw new ValidationException(
                    "COMPUTE_PROBE_CAPABILITY_MISMATCH",
                    "The probe did not confirm every configured task kind.");
        }
        if (command.cpuMillis() < node.getCpuMillis()
                || command.memoryBytes() < node.getMemoryBytes()
                || command.scratchBytes() < node.getScratchBytes()) {
            throw new ValidationException(
                    "COMPUTE_PROBE_CAPACITY_MISMATCH",
                    "Observed capacity is below the configured node capacity.");
        }
        if (command.maxConcurrency() < node.getMaxConcurrency()) {
            throw new ValidationException(
                    "COMPUTE_PROBE_CAPACITY_MISMATCH",
                    "Observed concurrency is below the configured node concurrency.");
        }
        Instant now = clock.instant();
        Instant expiresAt = now.plus(PROBE_VALIDITY);
        ComputeNodeProbeEntity probe = new ComputeNodeProbeEntity(
                nodeId,
                workerId,
                securityMode,
                ComputeNodeRules.join(engines),
                ComputeNodeRules.join(taskKinds),
                command.cpuMillis(),
                command.memoryBytes(),
                command.scratchBytes(),
                command.maxConcurrency(),
                command.activeJobs(),
                ComputeNodeRules.normalizeDescription(command.message()),
                now,
                actorUserId,
                expiresAt);
        probeRepository.save(probe);
        node.markProbed(workerId, securityMode, expiresAt, actorUserId, now);
        return toView(probe);
    }

    @Transactional
    public ComputeNodeHealthRecordView recordHealth(
            long nodeId, ComputeNodeHealthStatus status, String message, long actorUserId) {
        ComputeNodeEntity node = requireNode(nodeId);
        if (!HEALTH_RECORDABLE_STATES.contains(node.getState())) {
            throw new ConflictException(
                    "COMPUTE_NODE_STATE_CONFLICT",
                    "Health can only be recorded for an active or maintained compute node.");
        }
        if (status == ComputeNodeHealthStatus.UNCHECKED) {
            throw new ValidationException(
                    "INVALID_COMPUTE_HEALTH_STATUS",
                    "Health status must be ONLINE or UNAVAILABLE.");
        }
        Instant now = clock.instant();
        ComputeNodeHealthRecordEntity record = new ComputeNodeHealthRecordEntity(
                nodeId, status, ComputeNodeRules.normalizeDescription(message), now, actorUserId);
        healthRecordRepository.save(record);
        node.recordHealth(status, now, actorUserId, now);
        return toView(record);
    }

    @Transactional(readOnly = true)
    public PageResult<ComputeNodeProbeView> listProbes(long nodeId, int page, int size) {
        ComputeNodeRules.validatePage(page, size);
        requireNode(nodeId);
        Page<ComputeNodeProbeEntity> result =
                probeRepository.findByNodeIdOrderByCheckedAtDescIdDesc(nodeId, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(ComputeNodeProbeService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<ComputeNodeHealthRecordView> listHealthRecords(long nodeId, int page, int size) {
        ComputeNodeRules.validatePage(page, size);
        requireNode(nodeId);
        Page<ComputeNodeHealthRecordEntity> result =
                healthRecordRepository.findByNodeIdOrderByCheckedAtDescIdDesc(nodeId, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(ComputeNodeProbeService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private ComputeNodeEntity requireNode(long nodeId) {
        return nodeRepository.findByIdAndDeletedAtIsNull(nodeId)
                .orElseThrow(() -> new NotFoundException("COMPUTE_NODE_NOT_FOUND", "Compute node was not found."));
    }

    private static ComputeNodeProbeView toView(ComputeNodeProbeEntity probe) {
        return new ComputeNodeProbeView(
                probe.getId(),
                probe.getNodeId(),
                probe.getWorkerId(),
                probe.getSecurityMode(),
                ComputeNodeRules.splitTokens(probe.getEngines()),
                ComputeNodeRules.splitTokens(probe.getTaskKinds()),
                probe.getCpuMillis(),
                probe.getMemoryBytes(),
                probe.getScratchBytes(),
                probe.getMaxConcurrency(),
                probe.getActiveJobs(),
                probe.getMessage(),
                probe.getCheckedAt(),
                probe.getCheckedByUserId(),
                probe.getExpiresAt());
    }

    private static ComputeNodeHealthRecordView toView(ComputeNodeHealthRecordEntity record) {
        return new ComputeNodeHealthRecordView(
                record.getId(),
                record.getNodeId(),
                record.getStatus(),
                record.getMessage(),
                record.getCheckedAt(),
                record.getCheckedByUserId());
    }
}
