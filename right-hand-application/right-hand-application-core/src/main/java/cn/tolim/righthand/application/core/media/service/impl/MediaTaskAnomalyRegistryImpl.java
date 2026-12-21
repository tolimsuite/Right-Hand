package cn.tolim.righthand.application.core.media.service.impl;

import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.service.MediaTaskAnomalyRegistry;
import cn.tolim.righthand.application.core.platform.domain.media.*;
import cn.tolim.righthand.application.core.platform.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MediaTaskAnomalyRegistryImpl
        implements MediaTaskAnomalyRegistry,
                cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionAnomalyObserver {
    private static final List<String> ACTIVE = List.of("WAIT_POLL", "WAIT_CALLBACK", "PROCESSING");
    private final RightHandMediaTaskAnomalyMapper mapper;
    private final RightHandMediaTaskAnomalyAuditMapper auditMapper;
    private final RightHandMediaTaskAnomalyConfigMapper configMapper;
    private final RightHandMediaTaskMapper taskMapper;
    private volatile RightHandMediaTaskAnomalyConfig cachedConfig;
    private volatile long configExpiresAt;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshSubmissionAnomalies(int maximumRows) {
        RightHandMediaTaskAnomalyConfig current = config();
        if (!Boolean.TRUE.equals(current.getEnabled())) return;
        int limit = Math.max(1, Math.min(maximumRows, 200));
        for (Long taskId : mapper.selectUnobservedSubmissions(current.getAnomalyThresholdSeconds(), limit)) {
            RightHandMediaTask task = taskMapper
                    .selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, taskId)
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (task == null || !"PENDING".equals(task.getStatus())) continue;
            if (mapper.insertSubmissionObservation(taskId, current.getAnomalyThresholdSeconds()) == 1) {
                RightHandMediaTaskAnomaly inserted = find(taskId);
                if (inserted != null) audit(inserted, "OBSERVE_SUBMISSION", "提交结果待核实", "PENDING");
            }
        }
        for (Long taskId : mapper.selectRecoveredSubmissions(limit)) {
            RightHandMediaTask task = taskMapper.selectById(taskId);
            if (task != null) resolveTerminal(taskId, task.getStatus(), "SUBMISSION_EVIDENCE_RECOVERED");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordQueryFailure(RightHandMediaTask task, String reason, ProviderTaskResult result) {
        if (task == null || task.getId() == null) return;
        task = taskMapper
                .selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, task.getId())
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null
                || !List.of("PENDING", "WAIT_POLL", "WAIT_CALLBACK", "PROCESSING")
                        .contains(task.getStatus())) return;

        RightHandMediaTaskAnomalyConfig config = config();
        if (!Boolean.TRUE.equals(config.getEnabled())) return;
        if ("PENDING".equals(task.getStatus())) {
            RightHandMediaTask current = taskMapper
                    .selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, task.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current != null
                    && "PENDING".equals(current.getStatus())
                    && mapper.insertSubmissionObservation(task.getId(), config.getAnomalyThresholdSeconds()) == 1) {
                RightHandMediaTaskAnomaly inserted = find(task.getId());
                if (inserted != null) audit(inserted, "OBSERVE_SUBMISSION", "提交结果待核实", "PENDING");
            }
            return;
        }
        if (!ACTIVE.contains(task.getStatus())) return;
        Date now = new Date();
        RightHandMediaTaskAnomaly anomaly = find(task.getId());
        if (anomaly == null) {
            insertObservation(task, reason, result, config, now);
            return;
        }
        if ("CLOSED".equals(anomaly.getStatus())) {
            reopen(anomaly, reason, result, config, now);
            return;
        }
        boolean pending =
                now.getTime() - anomaly.getFirstDetectedTime().getTime() >= config.getAnomalyThresholdSeconds() * 1000L;
        Date next = new Date(now.getTime() + (pending ? config.getAutoRecheckIntervalSeconds() : 60) * 1000L);
        mapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTaskAnomaly>()
                        .eq(RightHandMediaTaskAnomaly::getId, anomaly.getId())
                        .ne(RightHandMediaTaskAnomaly::getStatus, "CLOSED")
                        .set(RightHandMediaTaskAnomaly::getStatus, pending ? "PENDING" : "OBSERVING")
                        .set(
                                RightHandMediaTaskAnomaly::getFailureCount,
                                Objects.requireNonNullElse(anomaly.getFailureCount(), 0) + 1)
                        .set(RightHandMediaTaskAnomaly::getLastDetectedTime, now)
                        .set(RightHandMediaTaskAnomaly::getNextRecheckTime, next)
                        .set(RightHandMediaTaskAnomaly::getLastErrorMessage, limit(reason))
                        .set(
                                RightHandMediaTaskAnomaly::getLastProviderStatus,
                                result == null ? null : limit(result.getProviderStatus()))
                        .set(RightHandMediaTaskAnomaly::getUpdateBy, "scheduler")
                        .set(RightHandMediaTaskAnomaly::getUpdateTime, now));
        if (pending) {
            taskMapper.update(
                    null,
                    new LambdaUpdateWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, task.getId())
                            .in(RightHandMediaTask::getStatus, ACTIVE)
                            .set(RightHandMediaTask::getNextPollTime, next));
        }
    }

    @EventListener
    @Transactional(rollbackFor = Exception.class)
    public void onUpstreamReachable(
            cn.tolim.righthand.application.core.media.event.MediaTaskUpstreamReachableEvent event) {
        resolveTerminal(event.taskId(), event.taskStatus(), "UPSTREAM_REACHABLE");
    }

    @Override
    public void invalidateConfig() {
        cachedConfig = null;
        configExpiresAt = 0L;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolveTerminal(Long taskId, String taskStatus, String type) {
        RightHandMediaTaskAnomaly anomaly = find(taskId);
        if (anomaly == null || "CLOSED".equals(anomaly.getStatus())) return;
        RightHandMediaTask task = taskMapper.selectById(taskId);
        boolean compensationPending = task != null
                && "FAILED".equals(taskStatus)
                && List.of("FROZEN", "REFUNDING", "SETTLING").contains(task.getBillingStatus());
        String target = compensationPending ? "COMPENSATION_PENDING" : "CLOSED";
        Date now = new Date();
        int changed = mapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTaskAnomaly>()
                        .eq(RightHandMediaTaskAnomaly::getId, anomaly.getId())
                        .ne(RightHandMediaTaskAnomaly::getStatus, "CLOSED")
                        .set(RightHandMediaTaskAnomaly::getStatus, target)
                        .set(RightHandMediaTaskAnomaly::getResolutionType, type)
                        .set(RightHandMediaTaskAnomaly::getResolvedTime, compensationPending ? null : now)
                        .set(RightHandMediaTaskAnomaly::getUpdateBy, "scheduler")
                        .set(RightHandMediaTaskAnomaly::getUpdateTime, now));
        if (changed > 0) audit(anomaly, "RESOLVED", taskStatus, target);
    }

    @EventListener
    public void onCompleted(MediaTaskCompletedEvent event) {
        RightHandMediaTask task = taskMapper.selectById(event.getTaskId());
        if (task != null) {
            resolveTerminal(task.getId(), task.getStatus(), "TASK_EVENT_" + task.getStatus());
        }
    }

    private void insertObservation(
            RightHandMediaTask task,
            String reason,
            ProviderTaskResult result,
            RightHandMediaTaskAnomalyConfig config,
            Date now) {
        RightHandMediaTaskAnomaly anomaly = new RightHandMediaTaskAnomaly();
        anomaly.setTaskId(task.getId());
        anomaly.setStatus("OBSERVING");
        anomaly.setAnomalyType("QUERY_UNAVAILABLE");
        anomaly.setFailureCount(1);
        anomaly.setFirstDetectedTime(now);
        anomaly.setLastDetectedTime(now);
        anomaly.setNextRecheckTime(new Date(now.getTime() + config.getAnomalyThresholdSeconds() * 1000L));
        anomaly.setLastErrorMessage(limit(reason));
        anomaly.setLastProviderStatus(result == null ? null : limit(result.getProviderStatus()));
        anomaly.setCreateBy("scheduler");
        anomaly.setCreateTime(now);
        if (mapper.insertObservation(anomaly) == 1) {
            audit(anomaly, "OBSERVE", reason, "OBSERVING");
        }
    }

    private void reopen(
            RightHandMediaTaskAnomaly anomaly,
            String reason,
            ProviderTaskResult result,
            RightHandMediaTaskAnomalyConfig config,
            Date now) {
        int changed = mapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTaskAnomaly>()
                        .eq(RightHandMediaTaskAnomaly::getId, anomaly.getId())
                        .eq(RightHandMediaTaskAnomaly::getStatus, "CLOSED")
                        .set(RightHandMediaTaskAnomaly::getStatus, "OBSERVING")
                        .set(RightHandMediaTaskAnomaly::getFailureCount, 1)
                        .set(RightHandMediaTaskAnomaly::getFirstDetectedTime, now)
                        .set(RightHandMediaTaskAnomaly::getLastDetectedTime, now)
                        .set(
                                RightHandMediaTaskAnomaly::getNextRecheckTime,
                                new Date(now.getTime() + config.getAnomalyThresholdSeconds() * 1000L))
                        .set(RightHandMediaTaskAnomaly::getResolvedTime, null)
                        .set(RightHandMediaTaskAnomaly::getResolutionType, null)
                        .set(RightHandMediaTaskAnomaly::getLastErrorMessage, limit(reason))
                        .set(
                                RightHandMediaTaskAnomaly::getLastProviderStatus,
                                result == null ? null : limit(result.getProviderStatus()))
                        .set(RightHandMediaTaskAnomaly::getUpdateTime, now));
        if (changed > 0) audit(anomaly, "REOPEN", reason, "OBSERVING");
    }

    private RightHandMediaTaskAnomaly find(Long taskId) {
        return mapper
                .selectList(new LambdaQueryWrapper<RightHandMediaTaskAnomaly>()
                        .eq(RightHandMediaTaskAnomaly::getTaskId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private RightHandMediaTaskAnomalyConfig config() {
        long now = System.currentTimeMillis();
        RightHandMediaTaskAnomalyConfig local = cachedConfig;
        if (local != null && now < configExpiresAt) return local;
        RightHandMediaTaskAnomalyConfig config = configMapper.selectById(1L);
        if (config == null) {
            config = new RightHandMediaTaskAnomalyConfig();
            config.setId(1L);
            config.setEnabled(true);
            config.setAnomalyThresholdSeconds(1800);
            config.setAutoRecheckIntervalSeconds(300);
            config.setAdminRefreshSeconds(60);
        }
        cachedConfig = config;
        configExpiresAt = now + 30_000L;
        return config;
    }

    private void audit(RightHandMediaTaskAnomaly anomaly, String action, String reason, String after) {
        RightHandMediaTaskAnomalyAudit audit = new RightHandMediaTaskAnomalyAudit();
        audit.setAnomalyId(anomaly.getId());
        audit.setTaskId(anomaly.getTaskId());
        audit.setAction(action);
        audit.setOperatorName("scheduler");
        audit.setReason(limit(reason));
        audit.setBeforeStatus(anomaly.getStatus());
        audit.setAfterStatus(after);
        audit.setCreateBy("scheduler");
        audit.setCreateTime(new Date());
        auditMapper.insert(audit);
    }

    private static String limit(String value) {
        if (value == null) return null;
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
}
