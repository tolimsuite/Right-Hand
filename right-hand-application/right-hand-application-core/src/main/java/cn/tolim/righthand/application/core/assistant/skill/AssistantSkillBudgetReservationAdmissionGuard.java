package cn.tolim.righthand.application.core.assistant.skill;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeApprovalMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.executor.SkillExecutionContext;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AssistantSkillBudgetReservationAdmissionGuard {
    private static final String NORMAL = "0";
    private final RightHandAssistantSessionMapper sessions;
    private final RightHandRuntimeRunMapper runtimeRuns;
    private final RightHandRuntimeApprovalMapper approvals;
    private final RightHandRuntimeRunStepMapper runtimeSteps;
    private final RightHandSkillRunMapper skillRuns;
    private final RightHandSkillRunStepMapper skillSteps;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void assertMayReserve(SkillExecutionContext execution) {
        if (execution == null || execution.getRun() == null || execution.getStep() == null) {
            throw new ServiceException("Skill reservation admission identity is invalid");
        }
        AssistantSkillBudgetEnvelope envelope = execution.getAssistantBudgetEnvelope();
        AssistantSkillBudgetIdentity.validate(envelope);
        RightHandRuntimeRun discovered = runtimeRuns.selectById(envelope.getAssistantRuntimeRunId());
        if (discovered == null || discovered.getSessionId() == null) {
            throw new ServiceException("Assistant runtime is unavailable");
        }
        RightHandAssistantSession session = sessions
                .selectList(Wrappers.<RightHandAssistantSession>lambdaQuery()
                        .eq(RightHandAssistantSession::getId, discovered.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRun runtime = runtimeRuns
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .eq(RightHandRuntimeRun::getId, envelope.getAssistantRuntimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeApproval approval = approvals
                .selectList(Wrappers.<RightHandRuntimeApproval>lambdaQuery()
                        .eq(RightHandRuntimeApproval::getId, envelope.getApprovalId())
                        .eq(RightHandRuntimeApproval::getRunId, envelope.getAssistantRuntimeRunId())
                        .eq(RightHandRuntimeApproval::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep outerStep = runtimeSteps
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getId, envelope.getAssistantParentStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, envelope.getAssistantRuntimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandSkillRun skillRun = skillRuns
                .selectList(Wrappers.<RightHandSkillRun>lambdaQuery()
                        .eq(RightHandSkillRun::getId, execution.getRun().getId())
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandSkillRunStep skillStep = skillSteps
                .selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                        .eq(RightHandSkillRunStep::getId, execution.getStep().getId())
                        .eq(RightHandSkillRunStep::getRunId, execution.getRun().getId())
                        .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        Date now = new Date();
        if (session == null
                || runtime == null
                || approval == null
                || outerStep == null
                || skillRun == null
                || skillStep == null
                || !Objects.equals(session.getActiveRuntimeRunId(), runtime.getId())
                || !Objects.equals(session.getUserId(), runtime.getUserId())
                || Boolean.TRUE.equals(runtime.getStopRequested())
                || Set.of("PAUSING", "PAUSED", "RECONCILING", "STOPPED").contains(runtime.getStatus())
                || runtime.getLeaseOwner() == null
                || runtime.getLeaseOwner().isBlank()
                || runtime.getLeaseUntil() == null
                || !runtime.getLeaseUntil().after(now)
                || !Objects.equals(runtime.getFencingToken(), envelope.getAssistantRuntimeRunFencingToken())
                || !Objects.equals(outerStep.getFencingToken(), envelope.getAssistantParentStepFencingToken())
                || !Objects.equals(runtime.getBudgetAuthorizationId(), envelope.getBillingAuthorizationId())
                || !Objects.equals(approval.getBillingAuthorizationId(), envelope.getBillingAuthorizationId())
                || !Objects.equals(
                        approval.getBillingAuthorizationRevision(), envelope.getBillingAuthorizationRevision())
                || !"ACCEPTED".equals(approval.getStatus())
                || !Objects.equals(outerStep.getApprovalId(), approval.getId())
                || !Objects.equals(outerStep.getChildRunId(), skillRun.getId())
                || !Set.of("SUBMITTING", "INFLIGHT", "RUNNING").contains(outerStep.getStatus())
                || !"ACCEPTED".equals(outerStep.getProviderAcceptanceState())
                || !Objects.equals(skillRun.getUserId(), envelope.getPayerUserId())
                || !"RUNNING".equals(skillRun.getStatus())
                || !"PLANNED".equals(skillStep.getOrchestrationStatus())
                || !Objects.equals(
                        skillStep.getWorkflowAttempt(), execution.getStep().getWorkflowAttempt())) {
            throw new ServiceException("Skill reservation admission state has changed");
        }
    }
}
