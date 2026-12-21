package cn.tolim.righthand.application.core.previz.service;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.application.core.runtime.tool.*;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.io.IOException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public class PrevizSceneEditToolProvider implements RuntimeToolProvider {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PrevizSceneEditToolProvider.class);
    public static final String CODE = "right-hand.previz.scene-edit";
    public static final String INSPECT = "right-hand.previz.scene-inspect";
    private final PrevizSceneEditService edits;
    private final PrevizProjectService projects;
    private final RightHandAssistantSessionMapper sessions;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper steps;
    private static final String INPUT = """
        {"type":"object","required":["edits"],"properties":{"frame":{"type":"integer","minimum":0},"edits":{"type":"array","minItems":1,"maxItems":100,"items":{"type":"object","required":["field","value"],"properties":{"nodeId":{"type":"string"},"objectId":{"type":"string"},"field":{"type":"string","enum":["position","rotation","scale","color","visible","target"]},"value":{"oneOf":[{"type":"array","minItems":3,"maxItems":3,"items":{"type":"number"}},{"type":"string","pattern":"^#[a-fA-F0-9]{6}$"},{"type":"boolean"}]},"mode":{"type":"string","enum":["SET","OFFSET"]},"keyframe":{"type":"boolean"}},"additionalProperties":false}}},"additionalProperties":false}
        """;

    @Override
    public List<RuntimeToolRegistry.Descriptor> descriptors() {
        String readInput =
                "{\"type\":\"object\",\"properties\":{\"nodeId\":{\"type\":\"string\"},\"offset\":{\"type\":\"integer\",\"minimum\":0,\"maximum\":5000},\"limit\":{\"type\":\"integer\",\"minimum\":1,\"maximum\":200}},\"additionalProperties\":false}";
        return List.of(
                new RuntimeToolRegistry.Descriptor(
                        INSPECT,
                        "1.0.0",
                        SecureUtil.sha256(readInput + "\n{\"type\":\"object\"}"),
                        "查询当前三维场景对象",
                        "读取固定编辑快照。省略nodeId返回场景节点；指定GLB节点分页查询内部对象稳定ID、名称和父级，默认100项。只读取当前采用范围，不返回网格或源码。使用真实ID编辑，不猜测名称。",
                        readInput,
                        "{\"type\":\"object\"}",
                        "READ",
                        false,
                        "REQUEST_DIGEST",
                        false,
                        "REPLAY_SAFE",
                        List.of("previz.project")),
                new RuntimeToolRegistry.Descriptor(
                        CODE,
                        "1.0.0",
                        SecureUtil.sha256(INPUT + "\n{\"type\":\"object\"}"),
                        "修改三维对象属性与关键帧",
                        "直接修改已保存场景，不重新构建源码。nodeId填写当前PREVIZ_EDITOR中的场景节点ID；只有编辑GLB内部对象时才填写objectId，值为内部hf_id。人物、相机及普通图元只填nodeId，不把nodeId重复填入objectId。未指定目标时仅使用唯一选中对象。position米、rotation弧度、scale倍率；内部变换为来源姿态上的编辑偏移。OFFSET位置和旋转做加法、缩放做乘法；默认SET。省略frame用当前帧，已有动画更新该帧，keyframe=true添加关键帧。color用#RRGGBB，visible为布尔。可用于房屋、汽车、人物及组合零件。程序绑定固定工程版本，并保护锁定目标和并发编辑；成功以文档发布回执为准。",
                        INPUT,
                        "{\"type\":\"object\"}",
                        "DATABASE_WRITE",
                        false,
                        "IDEMPOTENCY_KEY",
                        false,
                        "RECONCILE_RECEIPT",
                        List.of("previz.project")));
    }

    @Override
    public RuntimeToolAvailability availability(
            RuntimeToolAvailabilityContext context, RuntimeToolRegistry.Descriptor descriptor) {
        return context != null && context.getUserId() != null && "PREVIZ_3DBOX".equals(context.getModuleCode())
                ? RuntimeToolAvailability.enabled()
                : RuntimeToolAvailability.unavailable("PREVIZ_PROJECT_REQUIRED");
    }

    @Override
    public OutputReferenceKind planningOutputReferenceKind(RuntimeToolRegistry.Descriptor descriptor) {
        return INSPECT.equals(descriptor.code())
                ? OutputReferenceKind.OBSERVATION
                : OutputReferenceKind.DURABLE_RECEIPT;
    }

    @Override
    public boolean requiresExecutionCheckpoint(RuntimeToolRegistry.Descriptor descriptor) {
        return CODE.equals(descriptor.code());
    }

    @Override
    public String activitySubject(RuntimeToolRegistry.Descriptor descriptor) {
        return INSPECT.equals(descriptor.code()) ? "三维对象查询" : "三维对象编辑";
    }

    @Override
    public RuntimeToolPreparation prepare(RuntimeToolInvocation invocation) {
        try {
            String project =
                    project(invocation.getUserId(), invocation.getRunId(), invocation.getContextManifestJson());
            String editorVersion = null;
            var refs = JSON.parseObject(invocation.getContextManifestJson()).getJSONArray("refs");
            for (Object raw : refs)
                if (raw instanceof JSONObject ref && "PREVIZ_EDITOR".equals(ref.getString("kind"))) {
                    var canonical = ref.getJSONObject("canonicalRef");
                    if (editorVersion != null
                            || canonical == null
                            || !project.equals(canonical.getString("previzProjectId")))
                        throw new ServiceException(Messages.get(
                                "error.application_core.previz.service.previz_scene_edit_tool_provider.1"));
                    editorVersion = canonical.getString("objectId");
                }
            if (editorVersion == null)
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.2"));
            return new RuntimeToolPreparation(
                    (INSPECT.equals(invocation.getToolCode())
                                    ? JSONObject.of(
                                            "projectId",
                                            project,
                                            "editorVersion",
                                            editorVersion,
                                            "request",
                                            JSON.parseObject(invocation.getArgumentsJson()))
                                    : edits.prepare(
                                            invocation.getUserId(),
                                            project,
                                            editorVersion,
                                            JSON.parseObject(invocation.getArgumentsJson())))
                            .toJSONString(),
                    null,
                    invocation.getOperationScope());
        } catch (RuntimeToolPreparationRejectedException rejected) {
            throw rejected;
        } catch (IllegalArgumentException invalid) {
            LOG.warn(Messages.get(
                    "log.application_core.previz.service.previz_scene_edit_tool_provider.1",
                    invocation.getRunId(),
                    invalid.getMessage()));
            throw new RuntimeToolPreparationRejectedException(
                    RuntimeToolPreparationRejectedException.Reason.TOOL_PREPARATION_ARGUMENTS_INVALID, invalid);
        } catch (IOException | ServiceException unavailable) {
            throw new RuntimeToolPreparationRejectedException(
                    RuntimeToolPreparationRejectedException.Reason.TOOL_PREPARATION_REFERENCE_CONTEXT_INVALID,
                    unavailable);
        }
    }

    @Override
    public RuntimeToolResult execute(RuntimeToolInvocation invocation) {
        if (!INSPECT.equals(invocation.getToolCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.3"));
        String project = project(invocation.getUserId(), invocation.getRunId(), invocation.getContextManifestJson());
        JSONObject args = JSON.parseObject(invocation.getArgumentsJson());
        try {
            var result = RuntimeToolResult.succeeded(edits.inspect(
                            invocation.getUserId(),
                            project,
                            args.getString("editorVersion"),
                            args.getJSONObject("request"))
                    .toJSONString());
            result.setSafeSummary(
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.7"));
            return result;
        } catch (IOException unavailable) {
            return failed(
                    "PREVIZ_OBJECT_READ_UNAVAILABLE",
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.8"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RuntimeToolResult executePrepared(
            RuntimeToolPreparedInvocation prepared,
            cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext budget) {
        if (INSPECT.equals(prepared.getToolCode())) return RuntimeToolProvider.super.executePrepared(prepared, budget);
        lockAndCheck(prepared, true);
        String project = project(prepared.getUserId(), prepared.getRunId(), prepared.getContextManifestJson());
        try {
            return result(edits.execute(
                    prepared.getUserId(),
                    project,
                    JSON.parseObject(prepared.getPreparedPayloadJson()),
                    operation(prepared),
                    () -> lockAndCheck(prepared, true)));
        } catch (IllegalArgumentException conflict) {
            LOG.warn(Messages.get(
                    "log.application_core.previz.service.previz_scene_edit_tool_provider.2",
                    prepared.getRunId(),
                    prepared.getRuntimeStepId(),
                    conflict.getMessage()));
            return failed("PREVIZ_EDIT_CONFLICT", conflict.getMessage());
        } catch (IOException unavailable) {
            return RuntimeToolResult.unknown(
                    "PREVIZ_EDIT_RECEIPT_PENDING",
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.9"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RuntimeToolResult reconcilePrepared(RuntimeToolPreparedInvocation prepared) {
        if (INSPECT.equals(prepared.getToolCode())) return RuntimeToolProvider.super.executePrepared(prepared, null);
        lockAndCheck(prepared, false);
        String project = project(prepared.getUserId(), prepared.getRunId(), prepared.getContextManifestJson());
        try {
            JSONObject receipt = edits.reconcile(prepared.getUserId(), project, operation(prepared));
            return receipt == null
                    ? failed(
                            "PREVIZ_EDIT_NOT_ENTERED",
                            Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.10"))
                    : result(receipt);
        } catch (IOException unavailable) {
            return RuntimeToolResult.unknown(
                    "PREVIZ_EDIT_RECEIPT_PENDING",
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.11"));
        }
    }

    private void lockAndCheck(RuntimeToolPreparedInvocation p, boolean execute) {
        if (p.getRunLease() == null
                || p.getStepLease() == null
                || p.getRuntimeStepId() == null
                || p.getPlanRevision() == null) throw new ServiceException("PREVIZ_EDIT_RUNTIME_REQUIRED");
        RightHandRuntimeRun discovered = runs.selectById(p.getRunId());
        if (discovered == null)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.4"));
        var session = sessions
                .selectList(new LambdaQueryWrapper<RightHandAssistantSession>()
                        .eq(RightHandAssistantSession::getId, discovered.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        var run = runs
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, p.getRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        var step = steps
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, p.getRuntimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, p.getRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        Date now = new Date();
        var a = p.getRunLease();
        var b = p.getStepLease();
        if (session == null
                || run == null
                || step == null
                || !Objects.equals(session.getUserId(), p.getUserId())
                || !Objects.equals(run.getUserId(), p.getUserId())
                || !CODE.equals(step.getToolCode())
                || !Objects.equals(step.getIdempotencyKey(), p.getIdempotencyKey())
                || !Objects.equals(step.getPlanRevision(), p.getPlanRevision())
                || !Objects.equals(a.getOwner(), b.getOwner())
                || !Objects.equals(run.getLeaseOwner(), a.getOwner())
                || !Objects.equals(run.getFencingToken(), a.getFencingToken())
                || !Objects.equals(step.getLeaseOwner(), b.getOwner())
                || !Objects.equals(step.getFencingToken(), b.getFencingToken())
                || run.getLeaseUntil() == null
                || !run.getLeaseUntil().after(now)
                || step.getLeaseUntil() == null
                || !step.getLeaseUntil().after(now)
                || execute
                        && (!Objects.equals(session.getActiveRuntimeRunId(), run.getId())
                                || Boolean.TRUE.equals(run.getStopRequested())
                                || !Set.of("READY", "RUNNING").contains(run.getStatus())
                                || !"SUBMITTING".equals(step.getStatus())))
            throw new ServiceException("PREVIZ_EDIT_LEASE_CHANGED");
    }

    private String project(Long actor, Long run, String manifest) {
        if (actor == null || run == null)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.5"));
        var invocation = new RuntimeToolInvocation();
        invocation.setContextManifestJson(manifest);
        String id = PrevizRuntimeToolProvider.bound(invocation).getString("previzProjectId");
        projects.requireWrite(actor, id);
        return id;
    }

    private String operation(RuntimeToolPreparedInvocation p) {
        if (p.getIdempotencyKey() == null || p.getIdempotencyKey().isBlank())
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.6"));
        return SecureUtil.sha256(p.getIdempotencyKey());
    }

    private RuntimeToolResult result(JSONObject receipt) {
        if (!"APPLIED".equals(receipt.getString("state")))
            return failed(
                    "PREVIZ_EDIT_NOT_APPLIED",
                    Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.12"));
        var result = RuntimeToolResult.succeeded(receipt.toJSONString());
        result.setSafeSummary(Messages.get("error.application_core.previz.service.previz_scene_edit_tool_provider.13"));
        return result;
    }

    private RuntimeToolResult failed(String code, String summary) {
        var result = new RuntimeToolResult();
        result.setStatus("FAILED");
        result.setErrorCode(code);
        result.setSafeSummary(summary);
        result.setRetryable(false);
        return result;
    }
}
