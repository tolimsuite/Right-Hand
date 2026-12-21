package cn.tolim.righthand.application.core.assistant.skill;

import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunTaskLink;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunTaskLinkMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class AssistantSkillStopReconciliationService {
    private static final String NORMAL = "0";
    private static final Set<String> ACTIVE_STEP = Set.of("WAITING_TASK", "INFLIGHT", "RECONCILING");
    private static final Set<String> TERMINAL_STEP = Set.of("OUTPUT_READY", "FAILED", "CANCELLED");
    private static final Set<String> TERMINAL_TASK =
            Set.of(MediaTaskStatus.SUCCEEDED.name(), MediaTaskStatus.FAILED.name(), MediaTaskStatus.CANCELLED.name());
    private static final Set<String> TERMINAL_RUN = Set.of("SUCCEEDED", "FAILED", "CANCELED");

    private final RightHandSkillRunMapper runs;
    private final RightHandSkillRunStepMapper steps;
    private final RightHandSkillRunTaskLinkMapper taskLinks;
    private final RightHandMediaTaskMapper mediaTasks;
    private final TaskCompletionService taskCompletionService;
    private final TransactionTemplate transactions;
    private final RightHandRuntimeRunMapper assistantRuns;
    private final RightHandRuntimeRunStepMapper assistantSteps;

    public void reconcile(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String assistantOuterStableStepKey,
            Integer assistantAttemptNo,
            Long userId,
            String operator) {
        RightHandSkillRun run = requireInvocation(
                assistantRuntimeRunId, assistantParentStepId, assistantOuterStableStepKey, assistantAttemptNo, userId);
        if (TERMINAL_RUN.contains(run.getStatus())) return;
        SkillTaskGraph graph = taskGraph(run);
        if (graph.linked().isEmpty() && !graph.hasUnlinkedActiveStep()) return;
        for (LinkedTask value : graph.linked()) {
            RightHandMediaTask task = requireTask(run, value.link());
            if (TERMINAL_TASK.contains(task.getStatus())) continue;
            if (Set.of("WAITING_TASK", "RECONCILING").contains(value.step().getOrchestrationStatus())
                    && Set.of(MediaTaskStatus.QUEUED.name(), MediaTaskStatus.PENDING.name())
                            .contains(task.getStatus())) {
                try {
                    taskCompletionService.cancelBudgetManagedUnsubmittedTask(task.getId());
                } catch (RuntimeException uncertain) {
                }
            }
        }
        SkillTaskGraph current = taskGraph(run);
        boolean allTerminal = !current.hasUnlinkedActiveStep()
                && !current.linked().isEmpty()
                && current.linked().stream()
                        .allMatch(value -> TERMINAL_TASK.contains(
                                requireTask(run, value.link()).getStatus()));
        if (allTerminal) settleTerminal(run.getId(), current.linked(), operator);
        else markReconciliationRequired(run.getId(), operator);
    }

    private RightHandSkillRun requireInvocation(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String stableStepKey,
            Integer attemptNo,
            Long userId) {
        if (assistantRuntimeRunId == null
                || assistantParentStepId == null
                || stableStepKey == null
                || attemptNo == null
                || userId == null) throw new ServiceException("Assistant Skill identity is invalid");
        List<RightHandSkillRun> matches = runs.selectByAssistantIdentity(
                assistantRuntimeRunId, assistantParentStepId, stableStepKey, attemptNo, userId);
        if (matches == null || matches.size() != 1) {
            throw new ServiceException(
                    matches == null || matches.isEmpty()
                            ? "Assistant Skill invocation is unavailable"
                            : "Assistant Skill identity is ambiguous");
        }
        RightHandSkillRun run = matches.get(0);
        if (!Objects.equals(userId, run.getUserId()) || !NORMAL.equals(run.getDelFlag()))
            throw new ServiceException("Assistant Skill invocation is unavailable");
        RightHandRuntimeRun outer = assistantRuns.selectById(assistantRuntimeRunId);
        if (outer == null
                || !NORMAL.equals(outer.getDelFlag())
                || !Objects.equals(userId, outer.getUserId())
                || !Boolean.TRUE.equals(outer.getStopRequested()))
            throw new ServiceException("Assistant run has not accepted STOP");
        RightHandRuntimeRunStep outerStep = assistantSteps.selectById(assistantParentStepId);
        if (outerStep == null
                || !NORMAL.equals(outerStep.getDelFlag())
                || !Objects.equals(outerStep.getRunId(), assistantRuntimeRunId)
                || !Objects.equals(outerStep.getChildRunId(), run.getId())
                || !"ASSISTANT_SKILL".equals(outerStep.getOperationKind())
                || !Objects.equals(outerStep.getStableStepId(), stableStepKey)
                || !Objects.equals(outerStep.getAttemptNo(), attemptNo))
            throw new ServiceException("Assistant Skill parent identity is invalid");
        return run;
    }

    private SkillTaskGraph taskGraph(RightHandSkillRun run) {
        List<RightHandSkillRunStep> persistedSteps = steps.selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                .eq(RightHandSkillRunStep::getRunId, run.getId())
                .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkillRunStep::getId));
        List<RightHandSkillRunTaskLink> persistedLinks =
                taskLinks.selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getRunId, run.getId())
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRunTaskLink::getId));
        List<LinkedTask> result = new ArrayList<>();
        boolean unlinkedActive = false;
        for (RightHandSkillRunStep step : persistedSteps) {
            List<RightHandSkillRunTaskLink> links = persistedLinks.stream()
                    .filter(value -> Objects.equals(value.getStepId(), step.getId()))
                    .toList();
            if (links.size() > 1) throw new ServiceException("Assistant Skill task identity is ambiguous");
            if (links.isEmpty()) {
                if (ACTIVE_STEP.contains(step.getOrchestrationStatus())) unlinkedActive = true;
                continue;
            }
            RightHandSkillRunTaskLink link = links.get(0);
            if (!Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                    || !Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt()))
                throw new ServiceException("Assistant Skill task binding is invalid");
            requireTask(run, link);
            result.add(new LinkedTask(step, link));
        }
        if (result.size() != persistedLinks.size())
            throw new ServiceException("Assistant Skill task identity is ambiguous");
        result.sort(Comparator.comparing(value -> value.step().getId()));
        return new SkillTaskGraph(result, unlinkedActive);
    }

    private void settleTerminal(Long runId, List<LinkedTask> expected, String operator) {
        transactions.executeWithoutResult(status -> {
            RightHandSkillRun run = lockRun(runId);
            if (TERMINAL_RUN.contains(run.getStatus())) return;
            Date now = new Date();
            for (LinkedTask value : expected) {
                RightHandSkillRunStep step = lockStep(runId, value.step().getId());
                RightHandSkillRunTaskLink link =
                        lockLink(runId, step.getId(), value.link().getMediaTaskId());
                if (!Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                        || !Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt())
                        || !Objects.equals(
                                link.getLogicalCallKey(), value.link().getLogicalCallKey()))
                    throw new ServiceException("Assistant Skill task binding has changed");
                RightHandMediaTask task = requireTask(run, link);
                if (!TERMINAL_TASK.contains(task.getStatus()))
                    throw new ServiceException("Assistant Skill terminal evidence is incomplete");
                String expectedStatus = MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        ? "OUTPUT_READY"
                        : MediaTaskStatus.FAILED.name().equals(task.getStatus()) ? "FAILED" : "CANCELLED";
                if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) {
                    if (!expectedStatus.equals(step.getOrchestrationStatus()))
                        throw new ServiceException("Assistant Skill terminal evidence has changed");
                    continue;
                }
                if (!ACTIVE_STEP.contains(step.getOrchestrationStatus()))
                    throw new ServiceException("Assistant Skill terminal state has changed");
                step.setOrchestrationStatus(expectedStatus);
                step.setUpdateBy(operator);
                step.setUpdateTime(now);
                if (steps.updateById(step) != 1)
                    throw new ServiceException("Assistant Skill terminal state has changed");
            }
            run.setStatus("CANCELED");
            run.setStage("FINALIZED");
            run.setFinishedAt(now);
            run.setUpdateBy(operator);
            run.setUpdateTime(now);
            if (runs.updateById(run) != 1) throw new ServiceException("Assistant Skill cancellation state has changed");
        });
    }

    private void markReconciliationRequired(Long runId, String operator) {
        transactions.executeWithoutResult(status -> {
            RightHandSkillRun run = lockRun(runId);
            if (TERMINAL_RUN.contains(run.getStatus())) return;
            Date now = new Date();
            List<RightHandSkillRunStep> current = steps.selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                    .eq(RightHandSkillRunStep::getRunId, runId)
                    .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                    .orderByAsc(RightHandSkillRunStep::getId)
                    .last("FOR UPDATE"));
            for (RightHandSkillRunStep step : current) {
                if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) continue;
                if (ACTIVE_STEP.contains(step.getOrchestrationStatus())
                        && !"RECONCILING".equals(step.getOrchestrationStatus())) {
                    step.setOrchestrationStatus("RECONCILING");
                    step.setUpdateBy(operator);
                    step.setUpdateTime(now);
                    if (steps.updateById(step) != 1)
                        throw new ServiceException("Assistant Skill reconciliation state has changed");
                }
            }
            run.setStatus("RECONCILING");
            run.setStage("WAIT_TASK_RECONCILIATION");
            run.setUpdateBy(operator);
            run.setUpdateTime(now);
            if (runs.updateById(run) != 1)
                throw new ServiceException("Assistant Skill reconciliation state has changed");
        });
    }

    private RightHandSkillRun lockRun(Long runId) {
        RightHandSkillRun run = runs
                .selectList(Wrappers.<RightHandSkillRun>lambdaQuery()
                        .eq(RightHandSkillRun::getId, runId)
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null) throw new ServiceException("Assistant Skill invocation is unavailable");
        return run;
    }

    private RightHandSkillRunStep lockStep(Long runId, Long stepId) {
        RightHandSkillRunStep step = steps
                .selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                        .eq(RightHandSkillRunStep::getId, stepId)
                        .eq(RightHandSkillRunStep::getRunId, runId)
                        .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null) throw new ServiceException("Assistant Skill step is unavailable");
        return step;
    }

    private RightHandSkillRunTaskLink lockLink(Long runId, Long stepId, Long taskId) {
        RightHandSkillRunTaskLink link = taskLinks
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getRunId, runId)
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getMediaTaskId, taskId)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (link == null) throw new ServiceException("Assistant Skill task binding is unavailable");
        return link;
    }

    private RightHandMediaTask requireTask(RightHandSkillRun run, RightHandSkillRunTaskLink link) {
        RightHandMediaTask task = mediaTasks.selectById(link.getMediaTaskId());
        if (task == null
                || !Objects.equals(task.getUserId(), run.getUserId())
                || !Objects.equals(task.getBizTaskId(), run.getId())
                || !"SKILL_RUNTIME_STEP".equals(task.getBizTaskType())
                || !Objects.equals(link.getRunId(), run.getId())
                || !Objects.equals(task.getId(), link.getMediaTaskId())
                || !Objects.equals(task.getIdempotencyKey(), link.getLogicalCallKey()))
            throw new ServiceException("Assistant Skill media task identity is invalid");
        return task;
    }

    private record LinkedTask(RightHandSkillRunStep step, RightHandSkillRunTaskLink link) {}

    private record SkillTaskGraph(List<LinkedTask> linked, boolean hasUnlinkedActiveStep) {}
}
