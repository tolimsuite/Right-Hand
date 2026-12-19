package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeApprovalMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Objects;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class AssistantCompletedToolScopeVerifier {
    @Resource
    private RightHandRuntimeApprovalMapper approvals;

    @Resource
    private AssistantPlanExecutionScopeCodec scopeCodec;

    @Lazy
    @Resource
    private RuntimeToolRegistry toolRegistry;

    public boolean belongsToCurrentContext(Long userId, RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        check(
                userId != null
                        && userId > 0
                        && run != null
                        && run.getId() != null
                        && Objects.equals(userId, run.getUserId())
                        && run.getSessionId() != null
                        && step != null
                        && step.getId() != null
                        && Objects.equals(step.getRunId(), run.getId())
                        && "0".equals(step.getDelFlag())
                        && "SUCCEEDED".equals(step.getStatus())
                        && "TOOL".equals(step.getStepKind())
                        && "ASSISTANT_TOOL".equals(step.getOperationKind())
                        && step.getApprovalId() != null
                        && step.getPlanRevision() != null
                        && step.getPlanRevision() <= run.getPlanRevision(),
                "COMPLETED_TOOL_SCOPE_INVALID");
        RightHandRuntimeApproval approval = approvals.selectById(step.getApprovalId());
        check(
                approval != null
                        && "0".equals(approval.getDelFlag())
                        && Objects.equals(approval.getRunId(), run.getId())
                        && Objects.equals(approval.getUserId(), userId)
                        && Objects.equals(approval.getPlanRevision(), step.getPlanRevision())
                        && "PLAN_EXECUTION".equals(approval.getScopeKind())
                        && ("ACCEPTED".equals(approval.getStatus()) || "CONSUMED".equals(approval.getStatus())),
                "COMPLETED_TOOL_APPROVAL_INVALID");
        return Objects.equals(approval.getContextDigest(), run.getContextDigest());
    }

    public VerifiedRuntimeToolEffect require(Long userId, RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        check(
                userId != null
                        && userId > 0
                        && run != null
                        && run.getId() != null
                        && Objects.equals(userId, run.getUserId())
                        && run.getSessionId() != null
                        && step != null
                        && step.getId() != null
                        && Objects.equals(step.getRunId(), run.getId())
                        && "0".equals(step.getDelFlag())
                        && "SUCCEEDED".equals(step.getStatus())
                        && "TOOL".equals(step.getStepKind())
                        && "ASSISTANT_TOOL".equals(step.getOperationKind())
                        && step.getApprovalId() != null
                        && step.getAttemptNo() != null
                        && step.getAttemptNo() > 0
                        && StrUtil.isNotBlank(step.getToolCode())
                        && StrUtil.isNotBlank(step.getIdempotencyKey())
                        && StrUtil.isNotBlank(step.getOutputJson()),
                "COMPLETED_TOOL_SCOPE_INVALID");
        RightHandRuntimeApproval approval = approvals.selectById(step.getApprovalId());
        check(
                approval != null
                        && "0".equals(approval.getDelFlag())
                        && Objects.equals(approval.getRunId(), run.getId())
                        && Objects.equals(approval.getUserId(), userId)
                        && Objects.equals(approval.getPlanRevision(), step.getPlanRevision())
                        && Objects.equals(approval.getContextDigest(), run.getContextDigest())
                        && "PLAN_EXECUTION".equals(approval.getScopeKind())
                        && ("ACCEPTED".equals(approval.getStatus()) || "CONSUMED".equals(approval.getStatus())),
                "COMPLETED_TOOL_APPROVAL_INVALID");
        AssistantPlanExecutionScopeCodec.Persisted scope = scopeCodec.decode(approval.getScopeJson());
        check(
                scope.isTool()
                        && Objects.equals(scope.digest(), approval.getScopeDigest())
                        && Objects.equals(scope.requestDigest(), approval.getRequestDigest())
                        && Objects.equals(scope.context().getString("digest"), run.getContextDigest())
                        && Objects.equals(scope.decision().getLong("observedPlanRevision"), step.getPlanRevision())
                        && Objects.equals(scope.plan().getString("definitionDigest"), approval.getPlanDigest())
                        && Objects.equals(scope.plan().getString("stableStepId"), step.getStableStepId())
                        && Objects.equals(scope.plan().getInteger("position"), step.getPlanPosition())
                        && StrUtil.isNotBlank(scope.plan().getString("operationKind"))
                        && Objects.equals(
                                scope.plan().getString("operationKind"),
                                scope.operationScope().getOperationKind())
                        && "TOOL".equals(scope.plan().getString("executorKind"))
                        && Objects.equals(scope.plan().getString("bindingCode"), step.getToolCode())
                        && Objects.equals(scope.operationScope().getToolCode(), step.getToolCode()),
                "COMPLETED_TOOL_SCOPE_CHANGED");
        String invocationId = scope.decision().getString("invocationId");
        String expectedKey = "asst-op:"
                + SecureUtil.sha256(run.getId() + "\n" + step.getPlanRevision()
                                + "\n" + step.getStableStepId() + "\n" + step.getAttemptNo()
                                + "\n" + invocationId)
                        .substring(0, 56);
        String version = scope.plan().getString("bindingVersion");
        String schemaDigest = scope.tool().getString("schemaDigest");
        check(
                StrUtil.isNotBlank(invocationId)
                        && Objects.equals(expectedKey, step.getIdempotencyKey())
                        && StrUtil.isNotBlank(version)
                        && schemaDigest != null
                        && schemaDigest.matches("[0-9a-f]{64}")
                        && Objects.equals(
                                scope.argumentsJson(),
                                AssistantPlanExecutionJson.canonicalExplicitNulls(
                                        JSON.parseObject(scope.argumentsJson()))),
                "COMPLETED_TOOL_IDENTITY_CHANGED");
        toolRegistry.requirePinnedOutput(step.getToolCode(), version, schemaDigest, step.getOutputJson());
        List<String> refs = step.getOutputArtifactRef() == null
                ? List.of()
                : JSON.parseArray(step.getOutputArtifactRef(), String.class);
        return new VerifiedRuntimeToolEffect(
                userId,
                run.getSessionId(),
                run.getId(),
                step.getId(),
                step.getIdempotencyKey(),
                step.getToolCode(),
                version,
                schemaDigest,
                scope.executionManifestJson(),
                scope.argumentsJson(),
                step.getOutputJson(),
                refs == null ? List.of() : List.copyOf(refs),
                scope.preparedPayloadJson());
    }

    private void check(boolean valid, String code) {
        if (!valid) throw new ServiceException(code);
    }
}
