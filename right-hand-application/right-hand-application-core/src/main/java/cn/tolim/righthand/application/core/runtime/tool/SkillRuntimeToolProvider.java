package cn.tolim.righthand.application.core.runtime.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionNotEnteredException;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantApprovedSkillBindingProofService;
import cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantDiscoveryPlanService;
import cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantLoopExecutor;
import cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantPlanReadPolicy;
import cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionDecision;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionGuard;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantCompletedToolScopeVerifier;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantPackageReadReceiptService;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimePlan;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.runtime.SkillDraftProposalReceiptPolicy;
import cn.tolim.righthand.application.core.skill.service.SkillAuthoringStorageService;
import cn.tolim.righthand.application.core.skill.service.SkillPackageResourceLoader;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SkillRuntimeToolProvider implements RuntimeToolProvider {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private cn.tolim.righthand.application.core.runtime.assistant.AssistantModuleExtensionRegistry moduleRegistry;

    public static final String RESOLVE_VERSION = "right-hand.skill.resolve-version";
    public static final String READ_RESOURCE = "right-hand.skill.read-resource";
    public static final String PROPOSE_DRAFT = "right-hand.skill.propose-draft";
    public static final String PROPOSE_DRAFT_V2 = NativeSkillAuthoringContract.PROPOSE_DRAFT_V2;
    private static final String VERSION = "1.0.0";
    private static final String MANIFEST_SCHEMA = "assistant-context-manifest/v1";
    private static final String AUTHORING_SKILL_CODE = NativeSkillAuthoringContract.SKILL_CODE;
    private static final Map<String, String> AUTHORING_BRANCHES = NativeSkillAuthoringContract.SOURCE_BRANCHES;
    private static final Set<String> READABLE_PATHS = Set.of("SKILL.md", "system_prompt.md");

    private static final String RESOLVE_INPUT = """
            {"type":"object","required":["skillCode"],"additionalProperties":false,"properties":{
              "skillCode":{"type":"string","pattern":"^[a-z][a-z0-9_]{1,63}$"},
              "versionId":{"type":"integer","minimum":1}
            }}""";
    private static final String RESOLVE_OUTPUT = """
            {"type":"object","required":["skillCode","skillVersionId","versionCode","packageDigest","ownerType","visibility","invocationScope","executorType","masterPath","systemPromptPath","resourcePaths"],"properties":{
              "skillCode":{"type":"string"},"skillVersionId":{"type":"integer"},"versionCode":{"type":"string"},
              "packageDigest":{"type":"string"},"ownerType":{"type":"string"},"visibility":{"type":"string"},
              "invocationScope":{"type":"string"},"executorType":{"type":"string"},
              "masterPath":{"type":"string"},"systemPromptPath":{"type":"string"},
              "resourcePaths":{"type":"array","items":{"type":"string"}}
            }}""";
    private static final String READ_INPUT = """
            {"type":"object","required":["skillCode","versionId","path"],"additionalProperties":false,"properties":{
              "skillCode":{"type":"string","pattern":"^[a-z][a-z0-9_]{1,63}$"},
              "versionId":{"type":"integer","minimum":1},
              "path":{"type":"string","pattern":"^(SKILL\\.md|system_prompt\\.md|references/[a-z0-9][a-z0-9._/-]{0,180})$"},
              "masterDigest":{"type":"string","pattern":"^[0-9a-f]{64}$"}
            }}""";
    private static final String READ_OUTPUT = """
            {"type":"object","required":["skillCode","skillVersionId","packageDigest","path","resourceDigest","content"],"properties":{
              "skillCode":{"type":"string"},"skillVersionId":{"type":"integer"},"packageDigest":{"type":"string"},
              "path":{"type":"string"},"resourceDigest":{"type":"string"},"content":{"type":"string"}
            }}""";
    private static final String PROPOSE_INPUT = """
            {"type":"object","required":["skillCode","name","description","sourceMode","skillMarkdown","systemPrompt","inputSchema","outputSchema","defaultModelCode","selectableModelCodes","resources"],"additionalProperties":false,"properties":{
              "skillCode":{"type":"string","pattern":"^[a-z][a-z0-9_]{1,63}$"},
              "name":{"type":"string","minLength":1,"maxLength":100},
              "description":{"type":"string","maxLength":1000},
              "iconUrl":{"type":"string","maxLength":500},
              "sourceMode":{"type":"string","enum":["SCRATCH","CONVERSATION","CANVAS"]},
              "sourceRefs":{"type":"array","maxItems":32,"items":{"type":"object","required":["kind","canonicalRef"],"additionalProperties":false,"properties":{"kind":{"type":"string","enum":["FREE_CANVAS","CANVAS_RESOURCE","FLOW_ENTITY","SCRIPT","DOCUMENT"]},"canonicalRef":{"type":"object"}}}},
              "skillMarkdown":{"type":"string","minLength":1,"maxLength":100000},
              "systemPrompt":{"type":"string","minLength":1,"maxLength":100000},
              "inputSchema":{"type":"object"},"outputSchema":{"type":"object"},"definition":{"type":"object"},
              "defaultModelCode":{"type":"string","minLength":1,"maxLength":100},
              "selectableModelCodes":{"type":"array","minItems":1,"maxItems":20,"items":{"type":"string","minLength":1,"maxLength":100}},
              "maxOutputTokens":{"type":"integer","minimum":1,"maximum":1600000},
              "contextWindowTokens":{"type":"integer","minimum":1024,"maximum":1600000},
              "safetyMarginTokens":{"type":"integer","minimum":0,"maximum":1600000},
              "resources":{"type":"array","maxItems":64,"items":{"type":"object","required":["key","path","content"],"additionalProperties":false,"properties":{
                "key":{"type":"string","pattern":"^[a-z0-9][a-z0-9._-]{0,99}$"},
                "path":{"type":"string","pattern":"^references/[a-z0-9][a-z0-9._/-]{0,180}$"},
                "mimeType":{"type":"string","maxLength":100},"content":{"type":"string","minLength":1,"maxLength":102400},"route":{"type":"object"}
              }}}
            }}""";
    private static final String PROPOSE_OUTPUT = """
            {"type":"object","required":["skillId","draftId","draftDigest","visibility","status","published"],"properties":{
              "skillId":{"type":"integer"},"draftId":{"type":"integer"},"draftDigest":{"type":"string"},
              "visibility":{"type":"string","enum":["PRIVATE"]},"status":{"type":"string","enum":["DRAFT"]},"published":{"enum":[false]},
              "sourceMode":{"type":"string"},"authorizedSourceCount":{"type":"integer"},
              "creatorSkillVersionId":{"type":"integer"},"creatorPackageDigest":{"type":"string"},
              "creatorMasterDigest":{"type":"string"}
            }}""";

    private final SkillPackageResourceLoader packages;
    private final SkillAuthoringStorageService authoringStorage;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeAgentVersionMapper agentVersions;
    private final RightHandRuntimeAgentMapper agents;
    private final AssistantApprovedSkillBindingProofService approvedSkillBindings;
    private final RightHandRuntimeAgentSkillRefMapper agentSkillRefs;
    private final RightHandRuntimeRunStepMapper runtimeSteps;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper skillVersions;
    private final RightHandSkillRunMapper skillRuns;
    private final RightHandSkillRunStepMapper skillRunSteps;
    private final AssistantCompletedToolScopeVerifier completedToolScopes;
    private final AssistantPackageReadReceiptService packageReadReceipts;
    private final SkillRuntimeEntrypointReadinessService skillReadiness;
    private final RuntimeOperationSubmissionGuard submissionGuard;

    @Override
    public List<RuntimeToolRegistry.Descriptor> descriptors() {
        return List.of(
                descriptor(
                        RESOLVE_VERSION,
                        "Resolve Skill version",
                        "Resolve one authorized published Skill to a fixed immutable version. Returns metadata only; read SKILL.md explicitly before reading a relevant reference.",
                        RESOLVE_INPUT,
                        RESOLVE_OUTPUT,
                        "READ",
                        "REQUEST_DIGEST"),
                descriptor(
                        READ_RESOURCE,
                        "Read Skill package resource",
                        "Read one authorized standard Skill package file. Read SKILL.md first; later reads are bound to that verified server receipt. masterDigest is compatibility metadata and never grants access.",
                        READ_INPUT,
                        READ_OUTPUT,
                        "READ",
                        "REQUEST_DIGEST"),
                descriptor(
                        PROPOSE_DRAFT,
                        "Save private Skill draft",
                        "Save a source-authorized proposal as an initial USER PRIVATE draft. This never publishes or activates the Skill. "
                                + NativeSkillAuthoringContract.storageInstruction(),
                        PROPOSE_INPUT,
                        PROPOSE_OUTPUT,
                        "DATABASE_WRITE",
                        "IDEMPOTENCY_KEY"),
                descriptor(
                        PROPOSE_DRAFT_V2,
                        "Save private Skill draft with explicit execution contract",
                        "保存已确认的私人Skill草稿，不发布、不启用。definition及definition.outputKind必填：文字方法明确TEXT，直接图片包明确IMAGE并提供capabilityCode。"
                                + "不能从正文推断或补齐执行类型。普通文字报告仅配置输出样例；需要业务JSON时同时配置字段及合法样例。"
                                + NativeSkillAuthoringContract.storageInstruction(),
                        SkillDraftProposalInputContract.schema(PROPOSE_INPUT),
                        PROPOSE_OUTPUT,
                        "DATABASE_WRITE",
                        "IDEMPOTENCY_KEY"));
    }

    @Override
    public RuntimeToolAvailability availability(
            RuntimeToolAvailabilityContext context, RuntimeToolRegistry.Descriptor descriptor) {
        if (context == null || context.getUserId() == null || context.getUserId() <= 0) {
            return RuntimeToolAvailability.unavailable("AUTHENTICATED_USER_REQUIRED");
        }
        if (NativeSkillAuthoringContract.isProposalTool(descriptor.code())
                && !"UNIVERSAL".equals(context.getModuleCode())) {
            return RuntimeToolAvailability.unavailable("UNIVERSAL_AGENT_REQUIRED");
        }
        if (NativeSkillAuthoringContract.isProposalTool(descriptor.code())
                && (context.getWorkspaceId() == null || context.getWorkspaceId() <= 0)) {
            return RuntimeToolAvailability.unavailable("CANVAS_WORKSPACE_REQUIRED");
        }
        if (!(moduleRegistry == null
                ? Set.of("UNIVERSAL", "SCREENWRITER", "SPATIAL_PREVIS").contains(context.getModuleCode())
                : moduleRegistry.moduleCodes().contains(context.getModuleCode()))) {
            return RuntimeToolAvailability.unavailable("ASSISTANT_MODULE_UNSUPPORTED");
        }
        return RuntimeToolAvailability.enabled();
    }

    @Override
    public OutputReferenceKind planningOutputReferenceKind(RuntimeToolRegistry.Descriptor descriptor) {
        return descriptor != null && NativeSkillAuthoringContract.isProposalTool(descriptor.code())
                ? OutputReferenceKind.DURABLE_RECEIPT
                : OutputReferenceKind.OBSERVATION;
    }

    @Override
    public RuntimeToolPreparation prepare(RuntimeToolInvocation invocation) {
        if (invocation != null && READ_RESOURCE.equals(invocation.getToolCode())) {
            JSONObject input = object(invocation.getArgumentsJson());
            String path = input.getString("path");
            if (path == null || !READABLE_PATHS.contains(path) && !safeReference(path)) {
                throw new RuntimeToolPreparationRejectedException(
                        RuntimeToolPreparationRejectedException.Reason.TOOL_PREPARATION_SKILL_RESOURCE_PATH_INVALID);
            }
        }
        return RuntimeToolProvider.super.prepare(invocation);
    }

    @Override
    public RuntimeToolResult execute(RuntimeToolInvocation invocation) {
        if (invocation == null || invocation.getUserId() == null || invocation.getUserId() <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.1"));
        }
        JSONObject input = object(invocation.getArgumentsJson());
        return switch (invocation.getToolCode()) {
            case RESOLVE_VERSION -> resolveResult(invocation, input);
            case READ_RESOURCE -> read(invocation, input);
            case PROPOSE_DRAFT, PROPOSE_DRAFT_V2 ->
                throw new ServiceException("SKILL_DRAFT_PREPARED_EXECUTION_REQUIRED");
            default -> throw new IllegalArgumentException("Unsupported Skill runtime tool");
        };
    }

    private RuntimeToolResult resolveResult(RuntimeToolInvocation invocation, JSONObject input) {
        try {
            return RuntimeToolResult.succeeded(resolve(invocation, input));
        } catch (SkillResolveRejectedException rejected) {
            return failed(rejected.code(), rejected.summary());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RuntimeToolResult executePrepared(
            RuntimeToolPreparedInvocation prepared, BillingBudgetContext billingBudgetContext) {
        if (billingBudgetContext != null) {
            throw new ServiceException("SKILL_DRAFT_PREPARED_IDENTITY_INVALID");
        }
        if (!NativeSkillAuthoringContract.isProposalTool(prepared == null ? null : prepared.getToolCode())) {
            return RuntimeToolProvider.super.executePrepared(prepared, null);
        }
        requirePreparedProposal(prepared);
        RuntimeOperationSubmissionDecision decision = submissionGuard.claim(submissionClaim(prepared));
        if (decision == RuntimeOperationSubmissionDecision.RECONCILE_ONLY) {
            return durableProposalReceipt(prepared);
        }
        try {
            RuntimeToolInvocation invocation = invocation(prepared);
            return RuntimeToolResult.succeeded(propose(invocation, object(invocation.getArgumentsJson())));
        } catch (MediaSubmissionNotEnteredException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new MediaSubmissionNotEnteredException("SKILL_DRAFT_NOT_ENTERED", failure);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public RuntimeToolResult reconcilePrepared(RuntimeToolPreparedInvocation prepared) {
        if (!NativeSkillAuthoringContract.isProposalTool(prepared == null ? null : prepared.getToolCode())) {
            return RuntimeToolProvider.super.reconcilePrepared(prepared);
        }
        requirePreparedProposal(prepared);
        return durableProposalReceipt(prepared);
    }

    private String resolve(RuntimeToolInvocation invocation, JSONObject input) {
        String skillCode = input.getString("skillCode");
        Long versionId = resolveDiscoveryVersion(invocation, skillCode, input.getLong("versionId"));
        AuthorizedAccess access = authorizedAccess(invocation, skillCode, versionId);
        SkillPackageResourceLoader.AuthorizedPackage authorized = access.packages();
        RightHandSkill skill = authorized.skill();
        RightHandSkillVersion version = authorized.version();
        JSONObject manifest = object(version.getManifestJson());
        LinkedHashSet<String> resourcePaths = new LinkedHashSet<>();
        JSONArray resources = manifest.getJSONArray("resources");
        if (resources != null) {
            for (Object raw : resources) {
                if (raw instanceof JSONObject item && safeReference(item.getString("path"))) {
                    resourcePaths.add(item.getString("path"));
                }
            }
        }
        JSONObject output = new JSONObject();
        output.put("skillCode", skill.getSkillCode());
        output.put("skillVersionId", version.getId());
        output.put("versionCode", version.getVersionCode());
        output.put("packageDigest", version.getPackageDigest());
        output.put("ownerType", skill.getOwnerType());
        output.put("visibility", skill.getVisibility());
        output.put("invocationScope", version.getInvocationScope());
        output.put("executorType", version.getExecutorType());
        output.put("masterPath", "SKILL.md");
        output.put("systemPromptPath", "system_prompt.md");
        output.put("resourcePaths", List.copyOf(resourcePaths));
        return output.toJSONString();
    }

    private Long resolveDiscoveryVersion(RuntimeToolInvocation invocation, String skillCode, Long requestedVersionId) {
        AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved =
                approvedSkillBindings.requirePersistedApproved(
                        invocation.getRunId(), invocation.getUserId(), invocation.getPlanRevision());
        JSONObject definition = object(approved.plan().getDefinitionJson());
        if (!NativeAssistantDiscoveryPlanService.isDiscovery(definition)) return requestedVersionId;
        if (StrUtil.isBlank(skillCode))
            throw rejectedResolve(
                    "SKILL_RESOLUTION_UNAUTHORIZED",
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.36"));

        List<RightHandRuntimeAgentSkillRef> fixed =
                agentSkillRefs.selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(
                                RightHandRuntimeAgentSkillRef::getAgentVersionId,
                                approved.run().getVersionId())
                        .eq(RightHandRuntimeAgentSkillRef::getSkillCode, skillCode));
        JSONObject request = object(approved.run().getRequestJson());
        return selectDiscoveryVersion(skillCode, requestedVersionId, fixed, request.getJSONObject("_selectedSkill"));
    }

    private static Long selectDiscoveryVersion(
            String skillCode, Long requestedVersionId, List<RightHandRuntimeAgentSkillRef> fixed, JSONObject selected) {
        Map<Long, String> candidates = new LinkedHashMap<>();
        if (fixed == null) fixed = List.of();
        for (RightHandRuntimeAgentSkillRef ref : fixed) {
            if (ref == null
                    || !Objects.equals(skillCode, ref.getSkillCode())
                    || ref.getSkillVersionId() == null
                    || ref.getSkillVersionId() <= 0
                    || StrUtil.isBlank(ref.getPackageDigest())
                    || !ref.getPackageDigest().matches("^[0-9a-f]{64}$"))
                throw rejectedResolve(
                        "SKILL_RESOLUTION_UNAUTHORIZED",
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.37"));
            String existing = candidates.putIfAbsent(ref.getSkillVersionId(), ref.getPackageDigest());
            if (existing != null && !Objects.equals(existing, ref.getPackageDigest()))
                throw rejectedResolve(
                        "SKILL_RESOLUTION_AMBIGUOUS",
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.38"));
        }

        if (selected != null
                && Objects.equals(skillCode, selected.getString("code"))
                && supportedSelectedRoute(selected)) {
            Long selectedVersionId = selected.getLong("versionId");
            String selectedDigest = selected.getString("packageDigest");
            if (selectedVersionId == null
                    || selectedVersionId <= 0
                    || StrUtil.isBlank(selectedDigest)
                    || !selectedDigest.matches("^[0-9a-f]{64}$"))
                throw rejectedResolve(
                        "SKILL_RESOLUTION_UNAUTHORIZED",
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.39"));
            String existing = candidates.putIfAbsent(selectedVersionId, selectedDigest);
            if (existing != null && !Objects.equals(existing, selectedDigest))
                throw rejectedResolve(
                        "SKILL_RESOLUTION_AMBIGUOUS",
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.38"));
        }

        if (requestedVersionId != null)
            candidates.entrySet().removeIf(entry -> !Objects.equals(entry.getKey(), requestedVersionId));
        if (candidates.isEmpty())
            throw rejectedResolve(
                    "SKILL_RESOLUTION_UNAUTHORIZED",
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.40"));
        if (candidates.size() != 1)
            throw rejectedResolve(
                    "SKILL_RESOLUTION_AMBIGUOUS",
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.38"));
        return candidates.keySet().iterator().next();
    }

    private static SkillResolveRejectedException rejectedResolve(String code, String summary) {
        return new SkillResolveRejectedException(code, summary);
    }

    private RuntimeToolResult read(RuntimeToolInvocation invocation, JSONObject input) {
        String skillCode = input.getString("skillCode");
        Long versionId = input.getLong("versionId");
        String path = input.getString("path");
        if (path == null || !READABLE_PATHS.contains(path) && !safeReference(path)) {
            return failed(
                    "TOOL_PREPARATION_SKILL_RESOURCE_PATH_INVALID",
                    Messages.get("error.application_core.skill.service.skill_package_disk_mirror.3"));
        }
        AuthorizedAccess access = authorizedAccess(invocation, skillCode, versionId);
        SkillPackageResourceLoader.AuthorizedPackage authorized = access.packages();
        RightHandSkillVersion version = authorized.version();
        if (!Objects.equals(versionId, version.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.2"));
        String master = packages.readAuthorizedResource(
                skillCode, versionId, "SKILL.md", invocation.getUserId(), access.admittedRun());
        String masterDigest = SecureUtil.sha256(master);
        if (!"SKILL.md".equals(path)) {
            final boolean masterRead;
            try {
                masterRead = hasVerifiedMasterRead(
                        invocation, access, skillCode, versionId, version.getPackageDigest(), master, masterDigest);
            } catch (AssistantPackageReadReceiptService.InvalidReceiptException invalid) {
                return failed(
                        "PACKAGE_READ_RECEIPT_INVALID",
                        Messages.get("error.application_core.runtime.tool.agent_package_runtime_tool_provider.9"));
            }
            if (!masterRead)
                return failed(
                        "SKILL_MASTER_READ_REQUIRED",
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.41"));
        }
        String content = "SKILL.md".equals(path)
                ? master
                : packages.readAuthorizedResource(
                        skillCode, versionId, path, invocation.getUserId(), access.admittedRun());
        JSONObject output = new JSONObject();
        output.put("skillCode", skillCode);
        output.put("skillVersionId", version.getId());
        output.put("packageDigest", version.getPackageDigest());
        output.put("path", path);
        output.put("resourceDigest", SecureUtil.sha256(content));
        output.put("content", content);
        return RuntimeToolResult.succeeded(output.toJSONString());
    }

    private boolean hasVerifiedMasterRead(
            RuntimeToolInvocation invocation,
            AuthorizedAccess access,
            String skillCode,
            Long versionId,
            String packageDigest,
            String master,
            String masterDigest) {
        if (invocation.getRuntimeStepId() == null)
            throw new AssistantPackageReadReceiptService.InvalidReceiptException("PACKAGE_READ_RECEIPT_STEP_INVALID");
        for (AssistantPackageReadReceiptService.VerifiedPackageRead read : packageReadReceipts.contextReadsBefore(
                invocation.getUserId(), access.run(), invocation.getRuntimeStepId())) {
            JSONObject output = read.observation();
            if (READ_RESOURCE.equals(read.toolCode())
                    && Objects.equals(skillCode, output.getString("skillCode"))
                    && Objects.equals(versionId, output.getLong("skillVersionId"))
                    && Objects.equals(packageDigest, output.getString("packageDigest"))
                    && "SKILL.md".equals(output.getString("path"))
                    && Objects.equals(masterDigest, output.getString("resourceDigest"))
                    && Objects.equals(master, output.getString("content"))) return true;
        }
        return false;
    }

    private RuntimeToolResult failed(String errorCode, String safeSummary) {
        RuntimeToolResult result = new RuntimeToolResult();
        result.setStatus("FAILED");
        result.setErrorCode(errorCode);
        result.setSafeSummary(safeSummary);
        result.setRetryable(false);
        return result;
    }

    private AuthorizedAccess authorizedAccess(RuntimeToolInvocation invocation, String skillCode, Long versionId) {
        AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved =
                approvedSkillBindings.requirePersistedApproved(
                        invocation.getRunId(), invocation.getUserId(), invocation.getPlanRevision());
        JSONObject approvedDefinition = object(approved.plan().getDefinitionJson());
        if (NativeAssistantDiscoveryPlanService.isDiscovery(approvedDefinition)) {
            if (versionId == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.3"));
            RightHandRuntimeAgentSkillRef fixed = agentSkillRefs
                    .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                            .eq(
                                    RightHandRuntimeAgentSkillRef::getAgentVersionId,
                                    approved.run().getVersionId())
                            .eq(RightHandRuntimeAgentSkillRef::getSkillCode, skillCode)
                            .eq(RightHandRuntimeAgentSkillRef::getSkillVersionId, versionId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (fixed == null || StrUtil.isBlank(fixed.getPackageDigest())) {
                return selectedDiscoveryAccess(invocation, approved, skillCode, versionId);
            }
            SkillPackageResourceLoader.AuthorizedPackage authorized =
                    packages.loadAuthorizedVersion(skillCode, versionId, invocation.getUserId(), true);
            if (!Objects.equals(authorized.skill().getSkillCode(), skillCode)
                    || !Objects.equals(authorized.version().getId(), versionId)
                    || !Objects.equals(authorized.version().getPackageDigest(), fixed.getPackageDigest()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.4"));
            return new AuthorizedAccess(authorized, true, approved.run());
        }
        try {
            return new AuthorizedAccess(
                    packages.loadAuthorizedVersion(skillCode, versionId, invocation.getUserId(), false),
                    false,
                    approved.run());
        } catch (RuntimeException ordinaryDenied) {
            if (versionId == null) throw ordinaryDenied;
            String approvedDigest = requireAdmittedToolVersion(invocation, skillCode, versionId);
            SkillPackageResourceLoader.AuthorizedPackage authorized =
                    packages.loadAuthorizedVersion(skillCode, versionId, invocation.getUserId(), true);
            if (!Objects.equals(authorized.skill().getSkillCode(), skillCode)
                    || !Objects.equals(authorized.version().getId(), versionId)
                    || !Objects.equals(authorized.version().getPackageDigest(), approvedDigest)) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.4"));
            }
            return new AuthorizedAccess(authorized, true, approved.run());
        }
    }

    private static boolean supportedSelectedRoute(JSONObject selected) {
        return selected != null
                && ("TEXT".equals(selected.getString("outputKind"))
                                && "SKILL".equals(selected.getString("executionRoute"))
                        || "IMAGE".equals(selected.getString("outputKind"))
                                && "TOOL_IMAGE".equals(selected.getString("executionRoute")));
    }

    private AuthorizedAccess selectedDiscoveryAccess(
            RuntimeToolInvocation invocation,
            AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved,
            String skillCode,
            Long versionId) {
        RightHandRuntimeRun run = approved.run();
        JSONObject request = object(run.getRequestJson());
        JSONObject selected = request.getJSONObject("_selectedSkill");
        String selectedVersion = selected == null ? null : selected.getString("versionId");
        String selectedDigest = selected == null ? null : selected.getString("packageDigest");
        if (selected == null
                || !Objects.equals(skillCode, selected.getString("code"))
                || !Objects.equals(String.valueOf(versionId), selectedVersion)
                || StrUtil.isBlank(selectedDigest)
                || !selectedDigest.matches("^[0-9a-f]{64}$")
                || !supportedSelectedRoute(selected)) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.assistant.native_assistant_loop_executor.1"));
        }
        SkillPackageResourceLoader.AuthorizedPackage authorized =
                packages.loadAuthorizedVersion(skillCode, versionId, invocation.getUserId(), true);
        RightHandSkill identity = authorized.skill();
        RightHandSkillVersion version = authorized.version();
        boolean liveOwnedEntrypoint = identity != null
                && version != null
                && Objects.equals(identity.getSkillCode(), skillCode)
                && ("USER".equals(identity.getOwnerType())
                                && Objects.equals(identity.getOwnerUserId(), invocation.getUserId())
                        || "IMAGE".equals(selected.getString("outputKind"))
                                && "PLATFORM".equals(identity.getOwnerType())
                                && "PUBLIC".equals(identity.getVisibility())
                                && "PUBLIC".equals(version.getVisibility())
                                && "PUBLISHED".equals(version.getPublishStatus()))
                && ("PRIVATE".equals(identity.getVisibility()) || "PUBLIC".equals(identity.getVisibility()))
                && "ENTRYPOINT".equals(identity.getInvocationScope())
                && "0".equals(identity.getStatus())
                && "0".equals(identity.getDelFlag())
                && Objects.equals(version.getId(), versionId)
                && Objects.equals(version.getSkillId(), identity.getId())
                && Objects.equals(version.getPackageDigest(), selectedDigest)
                && ("PRIVATE".equals(version.getVisibility()) || "PUBLIC".equals(version.getVisibility()))
                && ("PRIVATE".equals(version.getPublishStatus()) || "PUBLISHED".equals(version.getPublishStatus()))
                && "ENTRYPOINT".equals(version.getInvocationScope())
                && "PROMPT".equals(version.getExecutorType())
                && "0".equals(version.getStatus())
                && "0".equals(version.getDelFlag());
        if (!liveOwnedEntrypoint)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.5"));
        if ("IMAGE".equals(selected.getString("outputKind"))) {
            if (!cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsDefinition(
                            version.getDefinitionJson())
                    || !cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsSchemas(
                            version.getInputSchemaJson(), version.getOutputSchemaJson()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.6"));
        } else {
            skillReadiness.requireReadyMethod(identity, versionId, selectedDigest, invocation.getUserId(), true);
        }
        return new AuthorizedAccess(authorized, true, run);
    }

    private String requireAdmittedToolVersion(RuntimeToolInvocation invocation, String skillCode, Long versionId) {
        AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved =
                approvedSkillBindings.requirePersistedApproved(
                        invocation.getRunId(), invocation.getUserId(), invocation.getPlanRevision());
        RightHandRuntimeAgentSkillRef fixed = agentSkillRefs
                .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(
                                RightHandRuntimeAgentSkillRef::getAgentVersionId,
                                approved.run().getVersionId())
                        .eq(RightHandRuntimeAgentSkillRef::getSkillCode, skillCode)
                        .eq(RightHandRuntimeAgentSkillRef::getSkillVersionId, versionId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (fixed != null && StrUtil.isNotBlank(fixed.getPackageDigest())) return fixed.getPackageDigest();
        String packageDigest = approved.proof().packageDigest(skillCode, versionId);
        if (StrUtil.isBlank(packageDigest)) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.7"));
        }
        return packageDigest;
    }

    private String propose(RuntimeToolInvocation invocation, JSONObject input) {
        if (!isUniversalRun(invocation)) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.8"));
        }
        RightHandRuntimeRun creatorRun = runs.selectById(invocation.getRunId());
        if (creatorRun == null
                || !Objects.equals(creatorRun.getUserId(), invocation.getUserId())
                || creatorRun.getWorkspaceId() == null
                || creatorRun.getWorkspaceId() <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.9"));
        }
        String sourceMode = input.getString("sourceMode");
        JSONArray sourceRefs = input.getJSONArray("sourceRefs");
        CreatorEvidence creator = requireCreatorEvidence(invocation, sourceMode);
        int creatorSnapshotCount = StrUtil.isNotBlank(creator.branchPath()) ? 2 : 1;
        List<SkillAuthoringStorageService.AuthoringSourceSnapshot> authorizedRefs = new ArrayList<>(
                authorizeSources(invocation.getContextManifestJson(), sourceMode, sourceRefs, creatorSnapshotCount));
        JSONObject creatorRef = new JSONObject();
        creatorRef.put("skillCode", creator.skillCode());
        creatorRef.put("skillVersionId", creator.versionId());
        creatorRef.put("packageDigest", creator.packageDigest());
        creatorRef.put("masterDigest", creator.masterDigest());
        authorizedRefs.add(new SkillAuthoringStorageService.AuthoringSourceSnapshot(
                "CREATOR_SKILL_VERSION", creatorRef.toJSONString(), creator.masterDigest()));
        if (StrUtil.isNotBlank(creator.branchPath()) && StrUtil.isNotBlank(creator.branchDigest())) {
            JSONObject branchRef = new JSONObject();
            branchRef.put("skillCode", creator.skillCode());
            branchRef.put("skillVersionId", creator.versionId());
            branchRef.put("packageDigest", creator.packageDigest());
            branchRef.put("path", creator.branchPath());
            branchRef.put("resourceDigest", creator.branchDigest());
            authorizedRefs.add(new SkillAuthoringStorageService.AuthoringSourceSnapshot(
                    "CREATOR_SKILL_BRANCH", branchRef.toJSONString(), creator.branchDigest()));
        }
        if ("CONVERSATION".equals(sourceMode)) {
            RightHandRuntimeRun sourceRun = runs.selectById(invocation.getRunId());
            if (sourceRun == null || !Objects.equals(sourceRun.getUserId(), invocation.getUserId()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.10"));
            JSONObject canonical = new JSONObject();
            canonical.put("runtimeRunId", invocation.getRunId());
            canonical.put("planRevision", invocation.getPlanRevision());
            canonical.put("creatorStepId", invocation.getRuntimeStepId());
            authorizedRefs.add(new SkillAuthoringStorageService.AuthoringSourceSnapshot(
                    "CONVERSATION_RUN",
                    canonical.toJSONString(),
                    SecureUtil.sha256(StrUtil.blankToDefault(sourceRun.getRequestJson(), "") + "|"
                            + StrUtil.blankToDefault(invocation.getContextManifestJson(), ""))));
        }
        authorizedRefs = List.copyOf(authorizedRefs);

        SkillAdminRequests.CreateRequest identity = new SkillAdminRequests.CreateRequest();
        identity.setSkillCode(input.getString("skillCode"));
        identity.setName(input.getString("name"));
        identity.setDescription(input.getString("description"));
        identity.setIconUrl(input.getString("iconUrl"));
        identity.setVisibility("PRIVATE");
        identity.setInvocationScope("ENTRYPOINT");
        identity.setCacheToDisk(false);

        SkillPackageAdminRequests.DraftSaveRequest draft = new SkillPackageAdminRequests.DraftSaveRequest();
        draft.setDefaultModelCode(input.getString("defaultModelCode"));
        draft.setModelCode(input.getString("defaultModelCode"));
        draft.setSelectableModelCodes(strings(input.getJSONArray("selectableModelCodes"), 20));
        draft.setSkillMarkdown(input.getString("skillMarkdown"));
        draft.setSystemPrompt(input.getString("systemPrompt"));
        applyAuthoringExecutionContract(input, draft);
        cn.tolim.righthand.application.core.skill.service.SkillContractExamples.validate(
                "inputSchemaJson", draft.getInputSchemaJson());
        cn.tolim.righthand.application.core.skill.service.SkillContractExamples.validate(
                "outputSchemaJson", draft.getOutputSchemaJson());
        RightHandRuntimeRun authoringRun = runs.selectById(invocation.getRunId());
        if (authoringRun != null
                && cn.tolim.righthand.application.core.assistant.service.AssistantAutomaticTextExecution.enabled(
                        JSON.parseObject(authoringRun.getRequestJson()))) {
            JSONObject definition = JSON.parseObject(draft.getDefinitionJson());
            if ("TEXT".equals(definition.getString("outputKind"))) {
                JSONObject inputContract = JSON.parseObject(draft.getInputSchemaJson());
                JSONObject outputContract = JSON.parseObject(draft.getOutputSchemaJson());
                JSONObject fields = inputContract.getJSONObject("properties");
                if (fields != null && !fields.isEmpty() && !inputContract.containsKey("examples"))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.11"));
                if (!outputContract.containsKey("examples"))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.12"));
            }
        }
        draft.setMaxOutputTokens(orDefault(input.getInteger("maxOutputTokens"), 8192));
        draft.setContextWindowTokens(orDefault(input.getInteger("contextWindowTokens"), 128000));
        draft.setSafetyMarginTokens(orDefault(input.getInteger("safetyMarginTokens"), 8192));
        draft.setResources(resources(input.getJSONArray("resources")));
        draft.setRelations(List.of());

        String requestKey = proposalRequestKey(invocation, input);
        SkillAuthoringStorageService.AuthoringDraftReceipt receipt =
                authoringStorage.createPrivateDraft(new SkillAuthoringStorageService.AuthoringDraftCommand(
                        invocation.getUserId(),
                        invocation.getRunId(),
                        invocation.getRuntimeStepId(),
                        requestKey,
                        "runtime-skill-creator",
                        identity,
                        draft,
                        sourceMode,
                        authorizedRefs));
        return proposalOutput(receipt, invocation, input).toJSONString();
    }

    private static void applyAuthoringExecutionContract(
            JSONObject input, SkillPackageAdminRequests.DraftSaveRequest draft) {
        JSONObject definition = input.getJSONObject("definition");
        if (definition == null
                || !Set.of("TEXT", "IMAGE").contains(StrUtil.blankToDefault(definition.getString("outputKind"), ""))) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.13"));
        }
        if ("IMAGE".equals(definition.getString("outputKind"))) {
            if (!cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsDefinition(
                    definition.toJSONString())) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.14"));
            }
            draft.setInputSchemaJson(
                    cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.withExamples(
                            cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.INPUT_SCHEMA,
                            requireObject(input, "inputSchema")));
            draft.setOutputSchemaJson(
                    cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.withExamples(
                            cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.OUTPUT_SCHEMA,
                            requireObject(input, "outputSchema")));
        } else {
            draft.setInputSchemaJson(
                    requireObject(input, "inputSchema").toJSONString(JSONWriter.Feature.WriteMapNullValue));
            draft.setOutputSchemaJson(
                    requireObject(input, "outputSchema").toJSONString(JSONWriter.Feature.WriteMapNullValue));
        }
        draft.setDefinitionJson(definition.toJSONString());
    }

    private RuntimeToolResult durableProposalReceipt(RuntimeToolPreparedInvocation prepared) {
        RuntimeToolInvocation invocation = invocation(prepared);
        JSONObject input = object(invocation.getArgumentsJson());
        String requestKey = proposalRequestKey(invocation, input);
        SkillAuthoringStorageService.AuthoringDraftReceipt receipt = authoringStorage.findPrivateDraftReceipt(
                requestKey, invocation.getUserId(), invocation.getRunId(), invocation.getRuntimeStepId());
        if (receipt == null) {
            return RuntimeToolResult.unknown(
                    "SKILL_DRAFT_RECEIPT_NOT_FOUND",
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.42"));
        }
        return RuntimeToolResult.succeeded(
                proposalOutput(receipt, invocation, input).toJSONString());
    }

    private JSONObject proposalOutput(
            SkillAuthoringStorageService.AuthoringDraftReceipt receipt,
            RuntimeToolInvocation invocation,
            JSONObject input) {
        return SkillDraftProposalReceiptPolicy.project(
                receipt,
                invocation.getRunId(),
                invocation.getRuntimeStepId(),
                proposalRequestKey(invocation, input),
                input);
    }

    private String proposalRequestKey(RuntimeToolInvocation invocation, JSONObject input) {
        return SkillDraftProposalReceiptPolicy.requestKey(
                invocation.getRunId(), invocation.getRuntimeStepId(), invocation.getIdempotencyKey(), input);
    }

    private void requirePreparedProposal(RuntimeToolPreparedInvocation prepared) {
        if (prepared == null
                || prepared.getRunId() == null
                || prepared.getUserId() == null
                || prepared.getRuntimeStepId() == null
                || prepared.getPlanRevision() == null
                || StrUtil.isBlank(prepared.getStableStepId())
                || !NativeSkillAuthoringContract.isProposalTool(prepared.getToolCode())
                || StrUtil.isBlank(prepared.getIdempotencyKey())
                || prepared.getApprovalId() == null
                || StrUtil.isBlank(prepared.getArgumentsJson())
                || !Objects.equals(prepared.getArgumentsDigest(), SecureUtil.sha256(prepared.getArgumentsJson()))
                || StrUtil.isBlank(prepared.getPreparedPayloadJson())
                || !Objects.equals(
                        prepared.getPreparedPayloadDigest(), SecureUtil.sha256(prepared.getPreparedPayloadJson()))
                || !Objects.equals(prepared.getArgumentsJson(), prepared.getPreparedPayloadJson())) {
            throw new ServiceException("SKILL_DRAFT_RECEIPT_IDENTITY_INVALID");
        }
    }

    private RuntimeOperationSubmissionClaim submissionClaim(RuntimeToolPreparedInvocation prepared) {
        RuntimeOperationSubmissionClaim claim = new RuntimeOperationSubmissionClaim();
        claim.setRunId(prepared.getRunId());
        claim.setUserId(prepared.getUserId());
        claim.setStepId(prepared.getRuntimeStepId());
        claim.setApprovalId(prepared.getApprovalId());
        claim.setOperationKind("ASSISTANT_TOOL");
        claim.setIdempotencyKey(prepared.getIdempotencyKey());
        claim.setRunLease(prepared.getRunLease());
        claim.setStepLease(prepared.getStepLease());
        return claim;
    }

    private RuntimeToolInvocation invocation(RuntimeToolPreparedInvocation prepared) {
        RuntimeToolInvocation invocation = new RuntimeToolInvocation();
        invocation.setRunId(prepared.getRunId());
        invocation.setUserId(prepared.getUserId());
        invocation.setRuntimeStepId(prepared.getRuntimeStepId());
        invocation.setPlanRevision(prepared.getPlanRevision());
        invocation.setStableStepId(prepared.getStableStepId());
        invocation.setAttemptNo(prepared.getAttemptNo());
        invocation.setOperationKind(prepared.getOperationKind());
        invocation.setToolCode(prepared.getToolCode());
        invocation.setContractVersion(prepared.getContractVersion());
        invocation.setSchemaDigest(prepared.getSchemaDigest());
        invocation.setArgumentsJson(prepared.getPreparedPayloadJson());
        invocation.setArgumentsDigest(prepared.getPreparedPayloadDigest());
        invocation.setContextManifestJson(prepared.getContextManifestJson());
        invocation.setApprovalId(prepared.getApprovalId());
        invocation.setApprovedScopeDigest(prepared.getApprovedScopeDigest());
        invocation.setIdempotencyKey(prepared.getIdempotencyKey());
        invocation.setLease(prepared.getStepLease());
        invocation.setOperationScope(prepared.getOperationScope());
        return invocation;
    }

    private CreatorEvidence requireCreatorEvidence(RuntimeToolInvocation invocation, String sourceMode) {
        RightHandRuntimeRunStep current = runtimeSteps.selectById(invocation.getRuntimeStepId());
        if (current == null
                || !Objects.equals(current.getRunId(), invocation.getRunId())
                || !Objects.equals(current.getPlanRevision(), invocation.getPlanRevision())
                || !NativeSkillAuthoringContract.isProposalTool(current.getToolCode())
                || !Objects.equals(current.getToolCode(), invocation.getToolCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.15"));
        }
        AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved =
                approvedSkillBindings.requirePersistedApproved(
                        invocation.getRunId(), invocation.getUserId(), invocation.getPlanRevision());
        RightHandRuntimePlan plan = approved.plan();
        JSONObject definition = object(plan.getDefinitionJson());
        JSONArray steps = definition == null ? null : definition.getJSONArray("steps");
        JSONObject planned = null;
        if (steps != null) {
            for (Object raw : steps) {
                if (raw instanceof JSONObject candidate
                        && Objects.equals(candidate.getString("stableStepId"), current.getStableStepId())) {
                    planned = candidate;
                    break;
                }
            }
        }
        JSONArray dependsOn = planned == null ? null : planned.getJSONArray("dependsOn");
        if (dependsOn == null || dependsOn.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.16"));
        }
        List<String> dependencyIds = dependsOn.toJavaList(String.class);
        RightHandRuntimeRun sourceRun = runs.selectById(invocation.getRunId());
        RightHandRuntimeAgentVersion sourceAgentVersion =
                sourceRun == null ? null : agentVersions.selectById(sourceRun.getVersionId());
        JSONObject agentDefinition = sourceAgentVersion == null ? null : object(sourceAgentVersion.getDefinitionJson());
        if (sourceRun == null
                || !Objects.equals(sourceRun.getUserId(), invocation.getUserId())
                || sourceAgentVersion == null
                || !Objects.equals(sourceRun.getVersionDigest(), sourceAgentVersion.getPackageDigest())) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.17"));
        }
        if (NativeAssistantLoopExecutor.PROTOCOL_VERSION.equals(agentDefinition.getString("protocolVersion"))) {
            List<String> nativeDependencies =
                    List.copyOf(NativeAssistantPlanReadPolicy.ancestorStepIds(definition, current.getStableStepId()));
            return requireNativeCreatorEvidence(invocation, sourceMode, nativeDependencies, approved, sourceRun);
        }
        List<RightHandRuntimeRunStep> completed =
                runtimeSteps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getRunId, invocation.getRunId())
                        .eq(RightHandRuntimeRunStep::getPlanRevision, invocation.getPlanRevision())
                        .in(RightHandRuntimeRunStep::getStableStepId, dependencyIds)
                        .eq(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .isNotNull(RightHandRuntimeRunStep::getSkillVersionId)
                        .orderByDesc(RightHandRuntimeRunStep::getPlanPosition));
        for (RightHandRuntimeRunStep dependency : completed) {
            try {
                RightHandSkillVersion frozen = skillVersions.selectById(dependency.getSkillVersionId());
                RightHandSkill identity = frozen == null ? null : skills.selectById(frozen.getSkillId());
                RightHandSkillRun child =
                        dependency.getChildRunId() == null ? null : skillRuns.selectById(dependency.getChildRunId());
                String approvedDigest = frozen == null
                        ? null
                        : approved.proof().packageDigest("right_hand_skill_creator", frozen.getId());
                if (identity == null
                        || !"right_hand_skill_creator".equals(identity.getSkillCode())
                        || !Objects.equals(approvedDigest, frozen.getPackageDigest())
                        || child == null
                        || !Objects.equals(child.getUserId(), invocation.getUserId())
                        || !Objects.equals(child.getSkillId(), identity.getId())
                        || !Objects.equals(child.getSkillVersionId(), frozen.getId())
                        || !Objects.equals(child.getSkillConfigHash(), frozen.getPackageDigest())
                        || !"SUCCEEDED".equals(child.getStatus())
                        || !"METHOD".equals(child.getActionMode())
                        || !"0".equals(child.getDelFlag())) {
                    continue;
                }
                SkillPackageResourceLoader.AuthorizedPackage authorized = packages.loadAuthorizedVersion(
                        "right_hand_skill_creator", frozen.getId(), invocation.getUserId(), true);
                RightHandSkillVersion version = authorized.version();
                if (!Objects.equals(authorized.skill().getId(), identity.getId())
                        || !Objects.equals(version.getPackageDigest(), frozen.getPackageDigest())) continue;
                RightHandSkillRunStep method = skillRunSteps
                        .selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                                .eq(RightHandSkillRunStep::getRunId, child.getId())
                                .eq(RightHandSkillRunStep::getStepKey, "method")
                                .eq(RightHandSkillRunStep::getSkillVersionId, version.getId())
                                .eq(RightHandSkillRunStep::getOrchestrationStatus, "OUTPUT_READY")
                                .eq(RightHandSkillRunStep::getDelFlag, "0")
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                JSONObject checkpoint = method == null ? null : JSON.parseObject(method.getCheckpointJson());
                JSONArray resources = checkpoint == null ? null : checkpoint.getJSONArray("resources");
                String master = packages.readAuthorizedResource(
                        "right_hand_skill_creator", version.getId(), "SKILL.md", invocation.getUserId(), true);
                String expectedMasterDigest = SecureUtil.sha256(master);
                boolean masterRead = resources != null
                        && resources.stream().anyMatch(raw -> {
                            JSONObject resource = JSON.parseObject(JSON.toJSONString(raw));
                            return "__skill_md".equals(resource.getString("resourceKey"))
                                    && expectedMasterDigest.equals(resource.getString("digest"));
                        });
                if (masterRead) {
                    return new CreatorEvidence(
                            "right_hand_skill_creator",
                            version.getId(),
                            version.getPackageDigest(),
                            expectedMasterDigest,
                            null,
                            null);
                }
            } catch (RuntimeException unavailable) {
            }
        }
        throw new ServiceException(Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.18"));
    }

    private CreatorEvidence requireNativeCreatorEvidence(
            RuntimeToolInvocation invocation,
            String sourceMode,
            List<String> dependencyIds,
            AssistantApprovedSkillBindingProofService.PersistedApprovedPlan approved,
            RightHandRuntimeRun run) {
        String branchPath = AUTHORING_BRANCHES.get(sourceMode);
        if (branchPath == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.19"));
        List<RightHandRuntimeRunStep> completed =
                runtimeSteps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getRunId, invocation.getRunId())
                        .eq(RightHandRuntimeRunStep::getPlanRevision, invocation.getPlanRevision())
                        .in(RightHandRuntimeRunStep::getStableStepId, dependencyIds)
                        .eq(RightHandRuntimeRunStep::getStepKind, "TOOL")
                        .eq(RightHandRuntimeRunStep::getToolCode, READ_RESOURCE)
                        .eq(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .orderByAsc(RightHandRuntimeRunStep::getPlanPosition));
        Map<Long, Map<String, VerifiedRead>> reads = new LinkedHashMap<>();
        for (RightHandRuntimeRunStep dependency : completed) {
            VerifiedRuntimeToolEffect effect = completedToolScopes.require(invocation.getUserId(), run, dependency);
            JSONObject arguments = object(effect.argumentsJson());
            JSONObject output = object(effect.outputJson());
            String code = arguments.getString("skillCode");
            Long versionId = arguments.getLong("versionId");
            String path = arguments.getString("path");
            if (!AUTHORING_SKILL_CODE.equals(code) || !("SKILL.md".equals(path) || branchPath.equals(path))) continue;
            if (versionId == null
                    || versionId <= 0
                    || !Objects.equals(code, output.getString("skillCode"))
                    || !Objects.equals(versionId, output.getLong("skillVersionId"))
                    || !Objects.equals(path, output.getString("path"))
                    || StrUtil.isBlank(output.getString("packageDigest"))
                    || StrUtil.isBlank(output.getString("content"))
                    || !Objects.equals(
                            output.getString("resourceDigest"), SecureUtil.sha256(output.getString("content")))) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.20"));
            }
            Map<String, VerifiedRead> versionReads = reads.computeIfAbsent(versionId, ignored -> new LinkedHashMap<>());
            VerifiedRead value = new VerifiedRead(dependency.getId(), arguments, output);
            VerifiedRead previous = versionReads.putIfAbsent(path, value);
            if (previous != null && !Objects.equals(previous.output().toJSONString(), output.toJSONString())) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.21"));
            }
        }
        for (Map.Entry<Long, Map<String, VerifiedRead>> candidate : reads.entrySet()) {
            VerifiedRead masterRead = candidate.getValue().get("SKILL.md");
            VerifiedRead branchRead = candidate.getValue().get(branchPath);
            if (masterRead == null || branchRead == null) continue;
            Long versionId = candidate.getKey();
            RightHandRuntimeAgentSkillRef fixed = agentSkillRefs
                    .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                            .eq(
                                    RightHandRuntimeAgentSkillRef::getAgentVersionId,
                                    approved.run().getVersionId())
                            .eq(RightHandRuntimeAgentSkillRef::getSkillCode, AUTHORING_SKILL_CODE)
                            .eq(RightHandRuntimeAgentSkillRef::getSkillVersionId, versionId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            String approvedDigest = fixed == null ? null : fixed.getPackageDigest();
            String masterDigest = masterRead.output().getString("resourceDigest");
            if (StrUtil.isBlank(approvedDigest)
                    || !Objects.equals(approvedDigest, masterRead.output().getString("packageDigest"))
                    || !Objects.equals(approvedDigest, branchRead.output().getString("packageDigest"))
                    || masterRead.stepId() == null
                    || branchRead.stepId() == null
                    || masterRead.stepId() >= branchRead.stepId()) continue;
            try {
                SkillPackageResourceLoader.AuthorizedPackage authorized =
                        packages.loadAuthorizedVersion(AUTHORING_SKILL_CODE, versionId, invocation.getUserId(), true);
                if (!Objects.equals(authorized.skill().getSkillCode(), AUTHORING_SKILL_CODE)
                        || !Objects.equals(authorized.version().getId(), versionId)
                        || !Objects.equals(authorized.version().getPackageDigest(), approvedDigest)) continue;
                String master = packages.readAuthorizedResource(
                        AUTHORING_SKILL_CODE, versionId, "SKILL.md", invocation.getUserId(), true);
                String branch = packages.readAuthorizedResource(
                        AUTHORING_SKILL_CODE, versionId, branchPath, invocation.getUserId(), true);
                String branchDigest = SecureUtil.sha256(branch);
                if (!Objects.equals(master, masterRead.output().getString("content"))
                        || !Objects.equals(masterDigest, SecureUtil.sha256(master))
                        || !Objects.equals(branch, branchRead.output().getString("content"))
                        || !Objects.equals(branchDigest, branchRead.output().getString("resourceDigest"))) continue;
                return new CreatorEvidence(
                        AUTHORING_SKILL_CODE, versionId, approvedDigest, masterDigest, branchPath, branchDigest);
            } catch (RuntimeException unavailable) {
            }
        }
        throw new ServiceException(Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.22"));
    }

    private boolean isUniversalRun(RuntimeToolInvocation invocation) {
        RightHandRuntimeRun run = invocation.getRunId() == null ? null : runs.selectById(invocation.getRunId());
        if (run == null || !Objects.equals(run.getUserId(), invocation.getUserId()) || run.getVersionId() == null) {
            return false;
        }
        RightHandRuntimeAgentVersion version = agentVersions.selectById(run.getVersionId());
        RightHandRuntimeAgent agent = version == null ? null : agents.selectById(version.getAgentId());
        return agent != null
                && "universal_canvas_agent".equals(agent.getAgentCode())
                && "0".equals(agent.getStatus())
                && "0".equals(agent.getDelFlag())
                && "0".equals(version.getStatus())
                && "0".equals(version.getDelFlag());
    }

    private List<SkillAuthoringStorageService.AuthoringSourceSnapshot> authorizeSources(
            String manifestJson, String sourceMode, JSONArray requested, int creatorSnapshotCount) {
        if (!Set.of("SCRATCH", "CONVERSATION", "CANVAS").contains(sourceMode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.23"));
        }
        JSONArray values = requested == null ? new JSONArray() : requested;
        int maximumDeclaredSources = 32 - creatorSnapshotCount - ("CONVERSATION".equals(sourceMode) ? 1 : 0);
        if (values.size() > maximumDeclaredSources)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.24"));
        if ("SCRATCH".equals(sourceMode) && !values.isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.25"));
        JSONObject manifest = object(manifestJson);
        if (!MANIFEST_SCHEMA.equals(manifest.getString("schemaVersion"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.26"));
        }
        JSONArray available = manifest.getJSONArray("refs");
        if (available == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.27"));
        List<SkillAuthoringStorageService.AuthoringSourceSnapshot> result = new ArrayList<>();
        boolean canvas = false;
        for (Object raw : values) {
            if (!(raw instanceof JSONObject requestedRef))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.28"));
            String kind = requestedRef.getString("kind");
            JSONObject canonical = requestedRef.getJSONObject("canonicalRef");
            if (StrUtil.isBlank(kind) || canonical == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.28"));
            JSONObject match = null;
            for (Object candidateRaw : available) {
                if (candidateRaw instanceof JSONObject candidate
                        && Objects.equals(kind, candidate.getString("kind"))
                        && readableAuthoringSource(kind, candidate.getString("access"))
                        && Objects.equals(canonical, candidate.getJSONObject("canonicalRef"))
                        && StrUtil.isNotBlank(candidate.getString("contentRef"))) {
                    match = candidate;
                    break;
                }
            }
            if (match == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.29"));
            canvas |= Set.of("FREE_CANVAS", "CANVAS_RESOURCE").contains(kind);
            result.add(new SkillAuthoringStorageService.AuthoringSourceSnapshot(
                    kind, canonical.toJSONString(), SecureUtil.sha256(match.getString("contentRef"))));
        }
        if ("CANVAS".equals(sourceMode) && !canvas)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.30"));
        return List.copyOf(result);
    }

    private static boolean readableAuthoringSource(String kind, String access) {
        return "READ".equals(access) || ("FREE_CANVAS".equals(kind) && "MUTATE".equals(access));
    }

    private List<SkillPackageAdminRequests.ResourceItem> resources(JSONArray values) {
        if (values == null || values.size() > 64)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.31"));
        Set<String> keys = new LinkedHashSet<>();
        Set<String> paths = new LinkedHashSet<>();
        List<SkillPackageAdminRequests.ResourceItem> result = new ArrayList<>();
        for (Object raw : values) {
            if (!(raw instanceof JSONObject source))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.31"));
            String key = source.getString("key");
            String path = source.getString("path");
            if (StrUtil.isBlank(key) || !keys.add(key) || !safeReference(path) || !paths.add(path)) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.32"));
            }
            SkillPackageAdminRequests.ResourceItem item = new SkillPackageAdminRequests.ResourceItem();
            item.setResourceKey(key);
            item.setFilePath(path);
            item.setResourceType("REFERENCE");
            item.setMimeType(StrUtil.blankToDefault(source.getString("mimeType"), "text/markdown"));
            item.setContent(source.getString("content"));
            JSONObject route = source.getJSONObject("route");
            item.setRouteJson(route == null ? "{}" : route.toJSONString());
            result.add(item);
        }
        return List.copyOf(result);
    }

    private List<String> strings(JSONArray values, int max) {
        if (values == null || values.isEmpty() || values.size() > max)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.33"));
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (Object raw : values) {
            String value = raw instanceof String ? ((String) raw).trim() : null;
            if (StrUtil.isBlank(value) || value.length() > 100 || !result.add(value)) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.33"));
            }
        }
        return List.copyOf(result);
    }

    private static JSONObject requireObject(JSONObject source, String field) {
        JSONObject value = source.getJSONObject(field);
        if (value == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.34"));
        return value;
    }

    private JSONObject object(String json) {
        try {
            JSONObject result = JSON.parseObject(json);
            if (result == null) throw new IllegalArgumentException();
            return result;
        } catch (RuntimeException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.35"));
        }
    }

    private boolean safeReference(String path) {
        return path != null
                && path.matches("references/[a-z0-9][a-z0-9._/-]{0,180}")
                && !path.contains("..")
                && !path.contains("//");
    }

    private int orDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private RuntimeToolRegistry.Descriptor descriptor(
            String code,
            String name,
            String description,
            String input,
            String output,
            String sideEffect,
            String idempotency) {
        return new RuntimeToolRegistry.Descriptor(
                code,
                VERSION,
                SecureUtil.sha256(input + "\n" + output),
                name,
                description,
                input,
                output,
                sideEffect,
                false,
                idempotency,
                false,
                "REPLAY_SAFE",
                List.of("skill.package"));
    }

    private record AuthorizedAccess(
            SkillPackageResourceLoader.AuthorizedPackage packages, boolean admittedRun, RightHandRuntimeRun run) {}

    private static final class SkillResolveRejectedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String code;
        private final String summary;

        private SkillResolveRejectedException(String code, String summary) {
            super(code);
            this.code = code;
            this.summary = summary;
        }

        private String code() {
            return code;
        }

        private String summary() {
            return summary;
        }
    }

    private record CreatorEvidence(
            String skillCode,
            Long versionId,
            String packageDigest,
            String masterDigest,
            String branchPath,
            String branchDigest) {}

    private record VerifiedRead(Long stepId, JSONObject arguments, JSONObject output) {}
}
