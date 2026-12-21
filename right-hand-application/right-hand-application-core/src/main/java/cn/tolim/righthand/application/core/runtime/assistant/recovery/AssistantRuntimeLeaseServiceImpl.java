package cn.tolim.righthand.application.core.runtime.assistant.recovery;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.service.AssistantAutomaticTextExecution;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantRuntimeLeaseServiceImpl implements AssistantRuntimeLeaseService {
    private static final List<String> RECOVERABLE_RUN_STATES =
            Arrays.asList("READY", "RUNNING", "PAUSING", "RECONCILING");
    private static final List<String> CLAIMABLE_STEP_STATES =
            Arrays.asList("READY", "SUBMITTING", "INFLIGHT", "RECONCILING", "RETRY_WAIT");

    @Resource
    private RightHandRuntimeRunMapper runMapper;

    @Resource
    private RightHandRuntimeRunStepMapper stepMapper;

    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public List<Long> findDueRunIds(Date now, int limit) {
        requireTime(now);
        int boundedLimit = Math.max(1, Math.min(limit, 200));
        return runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .select(RightHandRuntimeRun::getId)
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .isNotNull(RightHandRuntimeRun::getSessionId)
                        .and(query -> query.in(RightHandRuntimeRun::getStatus, RECOVERABLE_RUN_STATES)
                                .or(waiting -> waiting.eq(RightHandRuntimeRun::getStatus, "WAITING_APPROVAL")
                                        .eq(RightHandRuntimeRun::getStopRequested, false)
                                        .in(RightHandRuntimeRun::getNextAction, AssistantAutomaticTextExecution.ACTIONS)
                                        .apply(
                                                "((CASE WHEN pg_input_is_valid(request_json,'jsonb') THEN request_json::jsonb ELSE '{}'::jsonb END) ->> '_automaticTextExecution') = {0}",
                                                AssistantAutomaticTextExecution.VERSION)))
                        .and(query -> query.isNull(RightHandRuntimeRun::getNextRetryAt)
                                .or()
                                .le(RightHandRuntimeRun::getNextRetryAt, now))
                        .and(query -> query.isNull(RightHandRuntimeRun::getLeaseUntil)
                                .or()
                                .le(RightHandRuntimeRun::getLeaseUntil, now))
                        .orderByAsc(RightHandRuntimeRun::getNextRetryAt)
                        .orderByAsc(RightHandRuntimeRun::getId)
                        .last("LIMIT " + boundedLimit))
                .stream()
                .map(RightHandRuntimeRun::getId)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public Optional<RuntimeLease> tryClaimRun(Long runId, String owner, Date now, Date leaseUntil) {
        requireClaim(runId, owner, now, leaseUntil);
        Date persistedLeaseUntil = databaseTime(leaseUntil);
        requireFuture(now, persistedLeaseUntil);
        int updated = runMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandRuntimeRun>()
                        .set(RightHandRuntimeRun::getLeaseOwner, owner)
                        .set(RightHandRuntimeRun::getLeaseUntil, persistedLeaseUntil)
                        .set(RightHandRuntimeRun::getUpdateBy, owner)
                        .set(RightHandRuntimeRun::getUpdateTime, now)
                        .setSql("fencing_token=COALESCE(fencing_token,0)+1")
                        .eq(RightHandRuntimeRun::getId, runId)
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .isNotNull(RightHandRuntimeRun::getSessionId)
                        .and(query -> query.in(RightHandRuntimeRun::getStatus, RECOVERABLE_RUN_STATES)
                                .or(waiting -> waiting.eq(RightHandRuntimeRun::getStatus, "WAITING_APPROVAL")
                                        .eq(RightHandRuntimeRun::getStopRequested, false)
                                        .in(RightHandRuntimeRun::getNextAction, AssistantAutomaticTextExecution.ACTIONS)
                                        .apply(
                                                "((CASE WHEN pg_input_is_valid(request_json,'jsonb') THEN request_json::jsonb ELSE '{}'::jsonb END) ->> '_automaticTextExecution') = {0}",
                                                AssistantAutomaticTextExecution.VERSION)))
                        .and(query -> query.isNull(RightHandRuntimeRun::getNextRetryAt)
                                .or()
                                .le(RightHandRuntimeRun::getNextRetryAt, now))
                        .and(query -> query.isNull(RightHandRuntimeRun::getLeaseUntil)
                                .or()
                                .le(RightHandRuntimeRun::getLeaseUntil, now)));
        if (updated != 1) {
            return Optional.empty();
        }
        RightHandRuntimeRun claimed = runMapper.selectById(runId);
        if (claimed == null
                || !owner.equals(claimed.getLeaseOwner())
                || claimed.getFencingToken() == null
                || !persistedLeaseUntil.equals(claimed.getLeaseUntil())) {
            throw new IllegalStateException("Runtime run lease claim was not persisted");
        }
        return Optional.of(lease(owner, claimed.getFencingToken(), claimed.getLeaseUntil()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public boolean renewRun(Long runId, RuntimeLease lease, Date now, Date leaseUntil) {
        requireLease(runId, lease, now);
        requireFuture(now, leaseUntil);
        Date persistedLeaseUntil = databaseTime(leaseUntil);
        requireFuture(now, persistedLeaseUntil);
        return runMapper.update(
                        null,
                        runLeaseUpdate(runId, lease)
                                .set(RightHandRuntimeRun::getLeaseUntil, persistedLeaseUntil)
                                .set(RightHandRuntimeRun::getUpdateBy, lease.getOwner())
                                .set(RightHandRuntimeRun::getUpdateTime, now)
                                .gt(RightHandRuntimeRun::getLeaseUntil, now))
                == 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public boolean releaseRun(Long runId, RuntimeLease lease, Date now) {
        requireLease(runId, lease, now);
        return runMapper.update(
                        null,
                        runLeaseUpdate(runId, lease)
                                .set(RightHandRuntimeRun::getLeaseOwner, null)
                                .set(RightHandRuntimeRun::getLeaseUntil, null)
                                .set(RightHandRuntimeRun::getUpdateBy, lease.getOwner())
                                .set(RightHandRuntimeRun::getUpdateTime, now))
                == 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public boolean deferAndReleaseRun(Long runId, RuntimeLease lease, Date now, Date nextRetryAt) {
        requireLease(runId, lease, now);
        requireFuture(now, nextRetryAt);
        return runMapper.update(
                        null,
                        runLeaseUpdate(runId, lease)
                                .set(RightHandRuntimeRun::getNextRetryAt, nextRetryAt)
                                .set(RightHandRuntimeRun::getLeaseOwner, null)
                                .set(RightHandRuntimeRun::getLeaseUntil, null)
                                .set(RightHandRuntimeRun::getUpdateBy, lease.getOwner())
                                .set(RightHandRuntimeRun::getUpdateTime, now))
                == 1;
    }

    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public boolean isRunLeaseCurrent(Long runId, RuntimeLease lease, Date now) {
        requireLease(runId, lease, now);
        return runMapper.selectCount(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, runId)
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .isNotNull(RightHandRuntimeRun::getSessionId)
                        .eq(RightHandRuntimeRun::getLeaseOwner, lease.getOwner())
                        .eq(RightHandRuntimeRun::getFencingToken, lease.getFencingToken())
                        .gt(RightHandRuntimeRun::getLeaseUntil, now))
                == 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public Optional<RuntimeLease> tryClaimStep(
            Long runId, Long stepId, RuntimeLease runLease, Date now, Date leaseUntil) {
        requireLease(runId, runLease, now);
        requirePositive(stepId, "stepId");
        requireFuture(now, leaseUntil);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, runId)
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (!matches(run, runLease, now)) {
            return Optional.empty();
        }
        Date boundedUntil = databaseTime(leaseUntil.after(run.getLeaseUntil()) ? run.getLeaseUntil() : leaseUntil);
        requireFuture(now, boundedUntil);
        int updated = stepMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandRuntimeRunStep>()
                        .set(RightHandRuntimeRunStep::getLeaseOwner, runLease.getOwner())
                        .set(RightHandRuntimeRunStep::getLeaseUntil, boundedUntil)
                        .set(RightHandRuntimeRunStep::getUpdateBy, runLease.getOwner())
                        .set(RightHandRuntimeRunStep::getUpdateTime, now)
                        .setSql("fencing_token=COALESCE(fencing_token,0)+1")
                        .eq(RightHandRuntimeRunStep::getId, stepId)
                        .eq(RightHandRuntimeRunStep::getRunId, runId)
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .apply(
                                "EXISTS (SELECT 1 FROM right_hand_runtime_run assistant_run "
                                        + "WHERE assistant_run.id=right_hand_runtime_run_step.run_id AND assistant_run.session_id IS NOT NULL)")
                        .in(RightHandRuntimeRunStep::getStatus, CLAIMABLE_STEP_STATES)
                        .and(query -> query.isNull(RightHandRuntimeRunStep::getLeaseUntil)
                                .or()
                                .le(RightHandRuntimeRunStep::getLeaseUntil, now)));
        if (updated != 1) {
            return Optional.empty();
        }
        RightHandRuntimeRunStep claimed = stepMapper.selectById(stepId);
        if (claimed == null
                || !Objects.equals(runId, claimed.getRunId())
                || !runLease.getOwner().equals(claimed.getLeaseOwner())
                || claimed.getFencingToken() == null
                || !boundedUntil.equals(claimed.getLeaseUntil())) {
            throw new IllegalStateException("Runtime step lease claim was not persisted");
        }
        return Optional.of(lease(runLease.getOwner(), claimed.getFencingToken(), claimed.getLeaseUntil()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public boolean renewStep(
            Long runId, Long stepId, RuntimeLease runLease, RuntimeLease stepLease, Date now, Date leaseUntil) {
        requireLease(runId, runLease, now);
        requireLease(runId, stepLease, now);
        requirePositive(stepId, "stepId");
        requireFuture(now, leaseUntil);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, runId)
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (!matches(run, runLease, now) || !Objects.equals(runLease.getOwner(), stepLease.getOwner())) {
            return false;
        }
        Date boundedUntil = databaseTime(leaseUntil.after(run.getLeaseUntil()) ? run.getLeaseUntil() : leaseUntil);
        requireFuture(now, boundedUntil);
        return stepMapper.update(
                        null,
                        stepLeaseUpdate(runId, stepId, stepLease)
                                .set(RightHandRuntimeRunStep::getLeaseUntil, boundedUntil)
                                .set(RightHandRuntimeRunStep::getUpdateBy, stepLease.getOwner())
                                .set(RightHandRuntimeRunStep::getUpdateTime, now)
                                .gt(RightHandRuntimeRunStep::getLeaseUntil, now))
                == 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public boolean releaseStep(Long runId, Long stepId, RuntimeLease lease, Date now) {
        requireLease(runId, lease, now);
        requirePositive(stepId, "stepId");
        return stepMapper.update(
                        null,
                        stepLeaseUpdate(runId, stepId, lease)
                                .set(RightHandRuntimeRunStep::getLeaseOwner, null)
                                .set(RightHandRuntimeRunStep::getLeaseUntil, null)
                                .set(RightHandRuntimeRunStep::getUpdateBy, lease.getOwner())
                                .set(RightHandRuntimeRunStep::getUpdateTime, now))
                == 1;
    }

    private LambdaUpdateWrapper<RightHandRuntimeRun> runLeaseUpdate(Long runId, RuntimeLease lease) {
        return new LambdaUpdateWrapper<RightHandRuntimeRun>()
                .eq(RightHandRuntimeRun::getId, runId)
                .eq(RightHandRuntimeRun::getDelFlag, "0")
                .isNotNull(RightHandRuntimeRun::getSessionId)
                .eq(RightHandRuntimeRun::getLeaseOwner, lease.getOwner())
                .eq(RightHandRuntimeRun::getFencingToken, lease.getFencingToken());
    }

    private LambdaUpdateWrapper<RightHandRuntimeRunStep> stepLeaseUpdate(Long runId, Long stepId, RuntimeLease lease) {
        return new LambdaUpdateWrapper<RightHandRuntimeRunStep>()
                .eq(RightHandRuntimeRunStep::getId, stepId)
                .eq(RightHandRuntimeRunStep::getRunId, runId)
                .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                .apply(
                        "EXISTS (SELECT 1 FROM right_hand_runtime_run assistant_run "
                                + "WHERE assistant_run.id=right_hand_runtime_run_step.run_id AND assistant_run.session_id IS NOT NULL)")
                .eq(RightHandRuntimeRunStep::getLeaseOwner, lease.getOwner())
                .eq(RightHandRuntimeRunStep::getFencingToken, lease.getFencingToken());
    }

    private boolean matches(RightHandRuntimeRun run, RuntimeLease lease, Date now) {
        return run != null
                && run.getSessionId() != null
                && lease.getOwner().equals(run.getLeaseOwner())
                && Objects.equals(lease.getFencingToken(), run.getFencingToken())
                && run.getLeaseUntil() != null
                && run.getLeaseUntil().after(now);
    }

    private RuntimeLease lease(String owner, Long fencingToken, Date leaseUntil) {
        RuntimeLease lease = new RuntimeLease();
        lease.setOwner(owner);
        lease.setFencingToken(fencingToken);
        lease.setLeaseUntil(leaseUntil);
        return lease;
    }

    private Date databaseTime(Date value) {
        return new Date(value.getTime() / 1000L * 1000L);
    }

    private void requireClaim(Long id, String owner, Date now, Date leaseUntil) {
        requirePositive(id, "runId");
        if (StrUtil.isBlank(owner) || owner.length() > 64) {
            throw new IllegalArgumentException("owner is invalid");
        }
        requireTime(now);
        requireFuture(now, leaseUntil);
    }

    private void requireLease(Long runId, RuntimeLease lease, Date now) {
        requirePositive(runId, "runId");
        requireTime(now);
        if (lease == null
                || StrUtil.isBlank(lease.getOwner())
                || lease.getOwner().length() > 64
                || lease.getFencingToken() == null
                || lease.getFencingToken() < 1
                || lease.getLeaseUntil() == null) {
            throw new IllegalArgumentException("lease is invalid");
        }
    }

    private void requireFuture(Date now, Date future) {
        requireTime(now);
        if (future == null || !future.after(now)) {
            throw new IllegalArgumentException("lease or retry deadline must be in the future");
        }
    }

    private void requireTime(Date value) {
        if (value == null) {
            throw new IllegalArgumentException("time is required");
        }
    }

    private void requirePositive(Long value, String field) {
        if (value == null || value < 1) {
            throw new IllegalArgumentException(field + " is invalid");
        }
    }
}
