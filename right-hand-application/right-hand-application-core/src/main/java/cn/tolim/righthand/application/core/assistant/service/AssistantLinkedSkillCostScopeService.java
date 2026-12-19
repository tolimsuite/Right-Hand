package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBudgetEnvelope;
import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBudgetIdentity;
import cn.tolim.righthand.application.core.billing.domain.RightHandBillingAuthorizationReservation;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunTaskLink;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunTaskLinkMapper;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class AssistantLinkedSkillCostScopeService {
    private static final int MAX_ROWS = 200;
    private static final int MAX_IDENTITY_JSON_CHARS = 131_072;

    @Resource
    private RightHandSkillRunMapper runs;

    @Resource
    private RightHandSkillRunStepMapper steps;

    @Resource
    private RightHandSkillRunTaskLinkMapper links;

    public Set<Long> identify(
            Long actorId,
            RightHandRuntimeRun parent,
            List<RightHandRuntimeRunStep> outerSteps,
            List<RightHandBillingAuthorizationReservation> reservations,
            Map<Long, RightHandMediaTask> tasks) {
        bounded(outerSteps.size());
        bounded(reservations.size());
        bounded(tasks.size());
        if (parent == null || parent.getId() == null || actorId == null || !Objects.equals(actorId, parent.getUserId()))
            return Set.of();
        Set<Long> roots = new HashSet<>();
        for (RightHandRuntimeRunStep outer : outerSteps)
            if ("SKILL".equals(outer.getStepKind())
                    && "ASSISTANT_SKILL".equals(outer.getOperationKind())
                    && outer.getChildRunId() != null) roots.add(outer.getChildRunId());
        if (roots.isEmpty() || reservations.stream().noneMatch(row -> "SKILL_TEXT".equals(row.getOperationKind())))
            return Set.of();
        bounded(roots.size());
        List<RightHandSkillRun> children = runs.selectList(new LambdaQueryWrapper<RightHandSkillRun>()
                .select(
                        RightHandSkillRun::getId,
                        RightHandSkillRun::getUserId,
                        RightHandSkillRun::getRootRunId,
                        RightHandSkillRun::getParentRunId,
                        RightHandSkillRun::getInvokeSource,
                        RightHandSkillRun::getSkillVersionId,
                        RightHandSkillRun::getSkillConfigHash,
                        RightHandSkillRun::getInputJson,
                        RightHandSkillRun::getDelFlag)
                .eq(RightHandSkillRun::getUserId, actorId)
                .eq(RightHandSkillRun::getDelFlag, "0")
                .and(query -> query.in(RightHandSkillRun::getId, roots).or().in(RightHandSkillRun::getRootRunId, roots))
                .orderByAsc(RightHandSkillRun::getId)
                .last("LIMIT 201"));
        bounded(children.size());
        if (children.isEmpty()) return Set.of();
        List<Long> childIds = children.stream().map(RightHandSkillRun::getId).toList();
        List<RightHandSkillRunStep> childSteps = steps.selectList(new LambdaQueryWrapper<RightHandSkillRunStep>()
                .select(
                        RightHandSkillRunStep::getId,
                        RightHandSkillRunStep::getRunId,
                        RightHandSkillRunStep::getStepExecutionId,
                        RightHandSkillRunStep::getWorkflowAttempt,
                        RightHandSkillRunStep::getDelFlag)
                .in(RightHandSkillRunStep::getRunId, childIds)
                .eq(RightHandSkillRunStep::getDelFlag, "0")
                .orderByAsc(RightHandSkillRunStep::getId)
                .last("LIMIT 201"));
        List<RightHandSkillRunTaskLink> childLinks = links.selectList(new LambdaQueryWrapper<
                        RightHandSkillRunTaskLink>()
                .select(
                        RightHandSkillRunTaskLink::getId, RightHandSkillRunTaskLink::getRunId,
                        RightHandSkillRunTaskLink::getStepId, RightHandSkillRunTaskLink::getStepExecutionId,
                        RightHandSkillRunTaskLink::getWorkflowAttempt, RightHandSkillRunTaskLink::getLogicalCallKey,
                        RightHandSkillRunTaskLink::getMediaTaskId, RightHandSkillRunTaskLink::getDelFlag)
                .in(RightHandSkillRunTaskLink::getRunId, childIds)
                .eq(RightHandSkillRunTaskLink::getDelFlag, "0")
                .orderByAsc(RightHandSkillRunTaskLink::getId)
                .last("LIMIT 201"));
        return classify(actorId, parent, outerSteps, reservations, children, childSteps, childLinks, tasks);
    }

    static Set<Long> classify(
            Long actorId,
            RightHandRuntimeRun parent,
            List<RightHandRuntimeRunStep> outerSteps,
            List<RightHandBillingAuthorizationReservation> reservations,
            List<RightHandSkillRun> children,
            List<RightHandSkillRunStep> childSteps,
            List<RightHandSkillRunTaskLink> childLinks,
            Map<Long, RightHandMediaTask> tasks) {
        bounded(outerSteps.size());
        bounded(reservations.size());
        bounded(children.size());
        bounded(childSteps.size());
        bounded(childLinks.size());
        bounded(tasks.size());
        if (parent == null || parent.getId() == null || actorId == null || !Objects.equals(actorId, parent.getUserId()))
            return Set.of();
        Map<Long, RightHandSkillRun> byRun = new HashMap<>();
        for (RightHandSkillRun child : children)
            if (child.getId() == null || byRun.put(child.getId(), child) != null)
                throw new IllegalStateException("Ambiguous linked Skill cost scope");
        Map<Long, RightHandSkillRunStep> byStep = new HashMap<>();
        for (RightHandSkillRunStep step : childSteps)
            if (step.getId() == null || byStep.put(step.getId(), step) != null)
                throw new IllegalStateException("Ambiguous linked Skill cost scope");
        Map<Long, Integer> reservationIds = new HashMap<>();
        Map<Long, Integer> taskIds = new HashMap<>();
        Map<String, Integer> traceIds = new HashMap<>();
        Map<String, Integer> callKeys = new HashMap<>();
        for (RightHandBillingAuthorizationReservation row : reservations) {
            reservationIds.merge(row.getId(), 1, Integer::sum);
            if (row.getMediaTaskId() != null) taskIds.merge(row.getMediaTaskId(), 1, Integer::sum);
            if (row.getBillingTraceId() != null) traceIds.merge(row.getBillingTraceId(), 1, Integer::sum);
            if (row.getLogicalCallKey() != null) callKeys.merge(row.getLogicalCallKey(), 1, Integer::sum);
        }
        Set<Long> identified = new HashSet<>();
        for (RightHandBillingAuthorizationReservation row : reservations) {
            if (!"SKILL_TEXT".equals(row.getOperationKind())
                    || row.getId() == null
                    || reservationIds.get(row.getId()) != 1
                    || row.getMediaTaskId() == null
                    || taskIds.get(row.getMediaTaskId()) != 1
                    || row.getBillingTraceId() == null
                    || traceIds.get(row.getBillingTraceId()) != 1
                    || row.getLogicalCallKey() == null
                    || callKeys.get(row.getLogicalCallKey()) != 1) continue;
            RightHandSkillRunStep step = byStep.get(row.getRuntimeStepId());
            RightHandSkillRun child = step == null ? null : byRun.get(step.getRunId());
            RightHandMediaTask task = tasks.get(row.getMediaTaskId());
            if (child == null || task == null) continue;
            List<RightHandSkillRunTaskLink> matchingLinks = childLinks.stream()
                    .filter(link -> Objects.equals(link.getStepId(), step.getId())
                            && Objects.equals(link.getMediaTaskId(), task.getId()))
                    .toList();
            if (matchingLinks.size() != 1) continue;
            int matchingOuterSteps = 0;
            for (RightHandRuntimeRunStep outer : outerSteps)
                if (matches(actorId, parent, outer, row, child, step, matchingLinks.get(0), task, byRun))
                    matchingOuterSteps++;
            if (matchingOuterSteps == 1) identified.add(row.getId());
        }
        return Set.copyOf(identified);
    }

    private static boolean matches(
            Long actorId,
            RightHandRuntimeRun parent,
            RightHandRuntimeRunStep outer,
            RightHandBillingAuthorizationReservation row,
            RightHandSkillRun child,
            RightHandSkillRunStep step,
            RightHandSkillRunTaskLink link,
            RightHandMediaTask task,
            Map<Long, RightHandSkillRun> byRun) {
        RightHandSkillRun root = byRun.get(outer.getChildRunId());
        if (!"0".equals(outer.getDelFlag())
                || !"SKILL".equals(outer.getStepKind())
                || !"ASSISTANT_SKILL".equals(outer.getOperationKind())
                || !Objects.equals(parent.getId(), outer.getRunId())
                || outer.getChildRunId() == null
                || root == null
                || outer.getSkillVersionId() == null
                || !Objects.equals(outer.getSkillVersionId(), root.getSkillVersionId())
                || !Objects.equals(parent.getId(), row.getRuntimeRunId())
                || !"0".equals(row.getDelFlag())
                || !"0".equals(step.getDelFlag())
                || !"0".equals(link.getDelFlag())
                || !Objects.equals(child.getId(), link.getRunId())
                || !Objects.equals(step.getStepExecutionId(), link.getStepExecutionId())
                || !Objects.equals(step.getWorkflowAttempt(), link.getWorkflowAttempt())
                || !Objects.equals(row.getAttemptNo(), step.getWorkflowAttempt())
                || row.getLogicalCallKey() == null
                || row.getLogicalCallKey().isBlank()
                || !Objects.equals(row.getLogicalCallKey(), link.getLogicalCallKey())
                || !Objects.equals(task.getIdempotencyKey(), link.getLogicalCallKey())
                || !Objects.equals(row.getMediaTaskId(), task.getId())
                || !Objects.equals(task.getUserId(), actorId)
                || !"TEXT".equals(task.getMediaType())
                || !"SKILL_RUNTIME_STEP".equals(task.getBizTaskType())
                || !Objects.equals(task.getBizTaskId(), child.getId())
                || row.getBillingTraceId() == null
                || row.getBillingTraceId().isBlank()
                || !Objects.equals(row.getBillingTraceId(), task.getBillingTraceId())
                || !descendsFrom(actorId, child, outer.getChildRunId(), byRun)) return false;
        try {
            if (child.getInputJson() == null
                    || child.getInputJson().length() > MAX_IDENTITY_JSON_CHARS
                    || task.getBillingSnapshotJson() == null
                    || task.getBillingSnapshotJson().length() > MAX_IDENTITY_JSON_CHARS) return false;
            JSONObject input = JSON.parseObject(child.getInputJson());
            AssistantSkillBudgetEnvelope envelope = input == null
                    ? null
                    : input.getObject("assistantBudgetEnvelope", AssistantSkillBudgetEnvelope.class);
            AssistantSkillBudgetIdentity.validate(envelope);
            BillingSnapshot snapshot = JSON.parseObject(task.getBillingSnapshotJson(), BillingSnapshot.class);
            return snapshot != null
                    && "RUN_AUTHORIZATION".equals(snapshot.getBudgetMode())
                    && Objects.equals(actorId, envelope.getPayerUserId())
                    && Objects.equals(child.getSkillVersionId(), envelope.getSkillVersionId())
                    && Objects.equals(child.getSkillConfigHash(), envelope.getPackageDigest())
                    && Objects.equals(parent.getId(), envelope.getAssistantRuntimeRunId())
                    && Objects.equals(outer.getId(), envelope.getAssistantParentStepId())
                    && Objects.equals(outer.getStableStepId(), envelope.getAssistantOuterStableStepKey())
                    && Objects.equals(outer.getAttemptNo(), envelope.getAssistantAttemptNo())
                    && Objects.equals(outer.getApprovalId(), envelope.getApprovalId())
                    && Objects.equals(row.getApprovalId(), envelope.getApprovalId())
                    && Objects.equals(row.getAuthorizationId(), envelope.getBillingAuthorizationId())
                    && Objects.equals(row.getAuthorizationRevision(), envelope.getBillingAuthorizationRevision())
                    && Objects.equals(
                            row.getStableStepKey(), AssistantSkillBudgetIdentity.stableStepKey(envelope, step))
                    && Objects.equals(snapshot.getBillingAuthorizationId(), row.getAuthorizationId())
                    && Objects.equals(snapshot.getBillingAuthorizationRevision(), row.getAuthorizationRevision())
                    && Objects.equals(snapshot.getBillingReservationId(), row.getId())
                    && Objects.equals(snapshot.getRuntimeRunId(), parent.getId())
                    && Objects.equals(snapshot.getRuntimeStepId(), step.getId())
                    && Objects.equals(
                            snapshot.getRuntimeRunFencingToken(), envelope.getAssistantRuntimeRunFencingToken())
                    && Objects.equals(
                            snapshot.getRuntimeStepFencingToken(), envelope.getAssistantParentStepFencingToken())
                    && Objects.equals(snapshot.getStableStepKey(), row.getStableStepKey())
                    && Objects.equals(snapshot.getBillingAttemptNo(), row.getAttemptNo())
                    && Objects.equals(snapshot.getLogicalCallKey(), row.getLogicalCallKey())
                    && row.getRequestDigest() != null
                    && !row.getRequestDigest().isBlank()
                    && Objects.equals(snapshot.getRequestDigest(), row.getRequestDigest());
        } catch (RuntimeException invalidIdentity) {
            return false;
        }
    }

    private static boolean descendsFrom(
            Long actorId, RightHandSkillRun child, Long rootId, Map<Long, RightHandSkillRun> byRun) {
        Set<Long> seen = new HashSet<>();
        RightHandSkillRun current = child;
        while (current != null && seen.size() < MAX_ROWS) {
            if (!seen.add(current.getId())
                    || !"0".equals(current.getDelFlag())
                    || !Objects.equals(actorId, current.getUserId())
                    || !Objects.equals(rootId, current.getRootRunId())
                    || !AssistantSkillBudgetIdentity.INVOKE_SOURCE.equals(current.getInvokeSource())) return false;
            if (Objects.equals(rootId, current.getId())) return current.getParentRunId() == null;
            current = byRun.get(current.getParentRunId());
        }
        return false;
    }

    private static void bounded(int size) {
        if (size > MAX_ROWS) throw new IllegalStateException("Linked Skill cost scope scan is incomplete");
    }
}
