package cn.tolim.righthand.application.core.runtime.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasRuntimeReservationService;
import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.service.GenerationInvocationContext;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver;
import cn.tolim.righthand.application.core.generation.service.IGenericGenerationFacade;
import cn.tolim.righthand.application.core.generation.vo.GenerationResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationTaskView;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentDraft;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeTestGrant;
import cn.tolim.righthand.application.core.runtime.dto.GenericRuntimeRequests;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.legacy.service.LegacyRuntimeAgentAdminService;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentDraftMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillDraft;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.dto.SkillInvocationRequests;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillDraftMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.service.ISkillInvocationService;
import cn.tolim.righthand.application.core.skill.service.ISkillPackageAdminService;
import cn.tolim.righthand.application.core.skill.service.SkillContractExamples;
import cn.tolim.righthand.application.core.skill.service.SkillMethodInputContract;
import cn.tolim.righthand.application.core.skill.service.SkillMethodOutputContract;
import cn.tolim.righthand.application.core.skill.service.SkillModelConfiguration;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillPackageResourceLoader;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeCapabilities;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.communal.integration.oss.util.MediaPayloadUrlNormalizer;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class GenericRuntimeService {
    private static final String NORMAL = "0";
    private static final String LEGACY_AGENT_FAMILY = LegacyRuntimeAgentRequests.LEGACY_PLAN;
    private static final String RUNTIME_BIZ_TASK_TYPE = "RUNTIME_RUN";
    private static final Set<String> TERMINAL = Set.of("SUCCEEDED", "FAILED", "CANCELED");
    private static final ObjectMapper CANONICAL_JSON =
            new ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    private final RightHandSkillMapper skills;
    private final RightHandRuntimeAgentMapper agents;
    private final RightHandRuntimeAgentVersionMapper agentVersions;
    private final RightHandRuntimeAgentDraftMapper agentDrafts;
    private final RightHandSkillDraftMapper skillDrafts;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper steps;
    private final RightHandMediaTaskMapper mediaTasks;
    private final RightHandRuntimeAgentSkillRefMapper skillRefs;
    private final SkillModelService modelService;
    private final SkillPackageResourceLoader resourceLoader;
    private final ISkillPackageAdminService skillPackages;
    private final ISkillInvocationService legacySkillRuntime;
    private final LegacyRuntimeAgentAdminService agentAdmin;
    private final RuntimeTestGrantService testGrants;
    private final RuntimeToolRegistry tools;
    private final IGenericGenerationFacade generation;
    private final TaskCompletionService taskCompletion;
    private final TransactionTemplate transactions;
    private final RedissonClient redisson;
    private final CanvasRuntimeReservationService reservations;
    private final CanvasAccessService canvasAccess;
    private final GenerationResourceResolver resourceResolver;
    private final MediaPayloadUrlNormalizer mediaPayloadUrlNormalizer;
    private final cn.tolim.righthand.application.core.billing.service.IAccountUpdateService retryAccounts;

    public JSONObject invoke(GenericRuntimeRequests.Invoke request, Long userId, String actor) {
        JSONObject delegated = invokeDelegatedIfConfigured(request, userId, actor);
        if (delegated != null) return delegated;
        return invokePrepared(request, userId, actor, null, null, null, request.getClientRequestId());
    }

    private JSONObject invokeDelegatedIfConfigured(GenericRuntimeRequests.Invoke request, Long userId, String actor) {
        if (!"AGENT".equals(request.getMemberType())) return null;
        RightHandRuntimeAgent agent = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getAgentCode, request.getMemberCode())
                        .eq(RightHandRuntimeAgent::getAgentFamily, LEGACY_AGENT_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (agent == null
                || !NORMAL.equals(agent.getStatus())
                || !("PUBLIC".equals(agent.getVisibility()) || Objects.equals(agent.getOwnerUserId(), userId)))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.1"));
        RightHandRuntimeAgentVersion version = agentVersions.selectById(agent.getCurrentVersionId());
        if (version == null || !NORMAL.equals(version.getStatus()) || !NORMAL.equals(version.getDelFlag()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.17"));
        requireLegacyAgentVersion(agent, version);
        LegacyRuntimeAgentRequests.DraftPayload definition = legacyDefinition(version);
        if (!"SKILL_ORCHESTRATOR".equals(definition.getExecutorType())) return null;
        if (request.getProjectId() == null || request.getCanvasNode() != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.2"));
        RightHandRuntimeAgentSkillRef pinned = skillRefs
                .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, version.getId())
                        .eq(RightHandRuntimeAgentSkillRef::getSkillCode, definition.getDelegatedSkillCode())
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (pinned == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.3"), 409);
        RightHandSkillVersion pinnedVersion = resourceLoader.loadVersion(pinned.getSkillVersionId());
        if (pinnedVersion == null
                || !NORMAL.equals(pinnedVersion.getStatus())
                || !NORMAL.equals(pinnedVersion.getDelFlag())
                || !Objects.equals(pinnedVersion.getSkillId(), pinned.getSkillId())
                || !Objects.equals(pinnedVersion.getPackageDigest(), pinned.getPackageDigest()))
            throw new ServiceException("Agent pinned Skill digest mismatch", 409);
        String selectedModel = StrUtil.blankToDefault(request.getModelCode(), definition.getDefaultModelCode());
        if (!definition.getSelectableModelCodes().contains(selectedModel)
                || !modelService.activeModels(List.of(selectedModel), "TEXT").containsKey(selectedModel))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.4"));
        SkillInvocationRequests.InvokeRequest delegated = new SkillInvocationRequests.InvokeRequest();
        delegated.setSkillCode(definition.getDelegatedSkillCode());
        delegated.setModelCode(selectedModel);
        delegated.setIdempotencyKey("agent-"
                + SecureUtil.sha256(agent.getId() + ":" + request.getClientRequestId())
                        .substring(0, 48));
        delegated.setProjectId(request.getProjectId());
        delegated.setEpisodeId(request.getEpisodeId());
        delegated.setPrompt(request.getPrompt());
        Map<String, Object> options = request.getParameters();
        delegated.setOperation(option(options, "operation", "AUTO"));
        delegated.setQualityMode(option(options, "qualityMode", "AUTO"));
        delegated.setStyle(option(options, "style", null));
        delegated.setGenre(option(options, "genre", null));
        delegated.setLanguage(option(options, "language", null));
        delegated.setTargetDurationSeconds(integerOption(options, "targetDurationSeconds"));
        delegated.setParentRunId(longOption(options, "parentRunId"));
        Object references = options == null ? null : options.get("skillReferences");
        if (references != null) {
            JSONArray raw = JSON.parseArray(JSON.toJSONString(references));
            if (raw.size() > 20)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.5"));
            delegated.setReferences(raw.toJavaList(SkillInvocationRequests.ReferenceItem.class));
        }
        ISkillInvocationService.LegacyFixedVersionResult result = legacySkillRuntime.invokeLegacyFixedVersion(
                delegated,
                pinned.getSkillVersionId(),
                pinned.getPackageDigest(),
                ISkillInvocationService.LegacyFixedVersionAuthority.publishedAgent(agent.getId(), version.getId()),
                userId,
                actor);
        return delegatedResponse(
                result, request.getClientRequestId(), agent.getAgentCode(), agent.getId(), version.getId(), null);
    }

    private static String option(Map<String, Object> options, String name, String fallback) {
        Object value = options == null ? null : options.get(name);
        if (value == null) return fallback;
        if (!(value instanceof String text))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.6"));
        return text;
    }

    private static Integer integerOption(Map<String, Object> options, String name) {
        Object value = options == null ? null : options.get(name);
        if (value == null) return null;
        if (!(value instanceof Number number))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.6"));
        return number.intValue();
    }

    private static Long longOption(Map<String, Object> options, String name) {
        Object value = options == null ? null : options.get(name);
        if (value == null) return null;
        if (!(value instanceof Number number))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.6"));
        return number.longValue();
    }

    public JSONObject tryDraft(
            GenericRuntimeRequests.DraftTryRun input, String memberType, Long adminUserId, String actor) {
        RightHandRuntimeTestGrant grant = testGrants.peek(input.getGrantId());
        if (!Objects.equals(grant.getAdminUserId(), adminUserId)
                || !Objects.equals(grant.getMemberType(), memberType)
                || !Objects.equals(grant.getDraftDigest(), input.getDraftDigest()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.7"), 403);
        Member member;
        String code;
        if ("SKILL".equals(memberType)) {
            RightHandSkillDraft draft = skillDrafts.selectById(input.getDraftId());
            if (draft == null
                    || !"EDITING".equals(draft.getStatus())
                    || !Objects.equals(draft.getOwnerUserId(), adminUserId)
                    || !Objects.equals(draft.getDraftDigest(), input.getDraftDigest()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.8"), 409);
            RightHandSkill identity = skills.selectById(draft.getSkillId());
            if (identity == null || !NORMAL.equals(identity.getDelFlag()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.9"));
            SkillPackageAdminRequests.PackagePayload body =
                    JSON.parseObject(draft.getDraftJson(), SkillPackageAdminRequests.PackagePayload.class);
            if (!Boolean.TRUE.equals(skillPackages.validateDraft(body).getValid()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.10"), 409);
            RightHandSkillVersion preview = new RightHandSkillVersion();
            preview.setId(draft.getId());
            preview.setSkillId(identity.getId());
            preview.setModelCode(StrUtil.blankToDefault(body.getDefaultModelCode(), body.getModelCode()));
            preview.setModelConfigJson(
                    SkillModelConfiguration.normalized(preview.getModelCode(), body.getSelectableModelCodes(), true)
                            .toJson());
            preview.setDefinitionJson(body.getDefinitionJson());
            preview.setSystemPrompt(body.getSystemPrompt());
            preview.setInputSchemaJson(body.getInputSchemaJson());
            preview.setOutputSchemaJson(body.getOutputSchemaJson());
            preview.setPackageDigest(draft.getDraftDigest());
            StringBuilder instruction = new StringBuilder(body.getSystemPrompt());
            int selected = 0;
            for (SkillPackageAdminRequests.ResourceItem resource : body.getResources()) {
                if (selected++ >= 4) break;
                if (instruction.length() + resource.getContent().length() > 100000)
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.11"));
                instruction
                        .append("\n\n参考资源 ")
                        .append(resource.getResourceKey())
                        .append(":\n")
                        .append(resource.getContent());
            }
            member = new Member(
                    "SKILL",
                    identity.getId(),
                    draft.getId(),
                    draft.getDraftDigest(),
                    instruction.toString(),
                    SkillModelService.outputKind(preview),
                    false,
                    1,
                    1,
                    600,
                    128000,
                    List.of(defaultStep()),
                    Map.of(),
                    preview);
            code = identity.getSkillCode();
        } else if ("AGENT".equals(memberType)) {
            RightHandRuntimeAgentDraft draft = agentDrafts.selectById(input.getDraftId());
            if (draft == null
                    || !"EDITING".equals(draft.getStatus())
                    || !Objects.equals(draft.getOwnerUserId(), adminUserId)
                    || !Objects.equals(draft.getDraftDigest(), input.getDraftDigest()))
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.7"),
                        409);
            RightHandRuntimeAgent identity = agents.selectById(draft.getAgentId());
            if (identity == null
                    || !NORMAL.equals(identity.getDelFlag())
                    || !LEGACY_AGENT_FAMILY.equals(identity.getAgentFamily()))
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.20"));
            LegacyRuntimeAgentRequests.DraftPayload body =
                    JSON.parseObject(draft.getDraftJson(), LegacyRuntimeAgentRequests.DraftPayload.class);
            if (!Boolean.TRUE.equals(agentAdmin.validate(body).getBoolean("valid")))
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.9"),
                        409);
            if ("SKILL_ORCHESTRATOR".equals(body.getExecutorType()))
                return tryDelegatedDraft(input, grant, identity, draft, body, actor);
            RightHandRuntimeAgentVersion preview = new RightHandRuntimeAgentVersion();
            preview.setId(draft.getId());
            preview.setAgentId(identity.getId());
            preview.setInstruction(body.getInstruction());
            preview.setDefinitionJson(JSON.toJSONString(body));
            preview.setPackageDigest(draft.getDraftDigest());
            Map<String, Long> pinned = new LinkedHashMap<>();
            if (!body.getAllowedSkillCodes().isEmpty()) {
                List<RightHandSkill> children = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .in(RightHandSkill::getSkillCode, body.getAllowedSkillCodes())
                        .eq(RightHandSkill::getStatus, NORMAL)
                        .eq(RightHandSkill::getDelFlag, NORMAL));
                for (RightHandSkill child : children) {
                    if (child.getCurrentVersionId() != null
                            && ("PUBLIC".equals(child.getVisibility())
                                    || Objects.equals(child.getOwnerUserId(), adminUserId)))
                        pinned.put(child.getSkillCode(), child.getCurrentVersionId());
                }
                if (pinned.size() != new LinkedHashSet<>(body.getAllowedSkillCodes()).size())
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.12"), 409);
            }
            member = new Member(
                    "AGENT",
                    identity.getId(),
                    draft.getId(),
                    draft.getDraftDigest(),
                    body.getInstruction(),
                    body.getOutputKind(),
                    Boolean.TRUE.equals(body.getClarificationEnabled()),
                    body.getMaxSteps(),
                    body.getMaxTaskCount(),
                    body.getMaxDurationSeconds(),
                    body.getMaxEstimatedTokens(),
                    body.getSteps().isEmpty() ? List.of(defaultStep()) : body.getSteps(),
                    pinned,
                    preview);
            code = identity.getAgentCode();
        } else
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.13"));
        if (!Objects.equals(grant.getMemberId(), member.id()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.14"), 403);
        JSONObject flat = JSON.parseObject(JSON.toJSONString(input));
        flat.put("memberType", memberType);
        flat.put("memberCode", code);
        flat.put(
                "clientRequestId",
                "trial-"
                        + SecureUtil.sha256(input.getGrantId() + ":" + input.getClientRequestId())
                                .substring(0, 48));
        return invokePrepared(
                flat.toJavaObject(GenericRuntimeRequests.Invoke.class),
                grant.getUserId(),
                actor,
                member,
                grant.getId(),
                adminUserId,
                input.getClientRequestId());
    }

    private JSONObject tryDelegatedDraft(
            GenericRuntimeRequests.DraftTryRun input,
            RightHandRuntimeTestGrant grant,
            RightHandRuntimeAgent identity,
            RightHandRuntimeAgentDraft draft,
            LegacyRuntimeAgentRequests.DraftPayload body,
            String actor) {
        if (!Objects.equals(grant.getMemberId(), identity.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.15"), 403);
        if (input.getProjectId() == null || input.getCanvasNode() != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.16"));
        canvasAccess.requireRole(input.getProjectId(), grant.getUserId(), "OWNER", "EDITOR");
        RightHandSkill skill = skills
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .eq(RightHandSkill::getSkillCode, body.getDelegatedSkillCode())
                        .eq(RightHandSkill::getStatus, NORMAL)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandSkillVersion selected = skill == null || skill.getCurrentVersionId() == null
                ? null
                : resourceLoader.loadVersion(skill.getCurrentVersionId());
        if (selected == null
                || !"ORCHESTRATOR".equals(selected.getExecutorType())
                || !NORMAL.equals(selected.getStatus())
                || !NORMAL.equals(selected.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.17"), 409);
        if (!("PUBLIC".equals(skill.getVisibility()) || Objects.equals(skill.getOwnerUserId(), grant.getAdminUserId())))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.18"), 403);
        String chosenModel = StrUtil.blankToDefault(input.getModelCode(), body.getDefaultModelCode());
        if (!body.getSelectableModelCodes().contains(chosenModel)
                || !modelService.activeModels(List.of(chosenModel), "TEXT").containsKey(chosenModel))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.19"), 409);
        modelService.resolve(selected, chosenModel);
        SkillInvocationRequests.InvokeRequest delegated = new SkillInvocationRequests.InvokeRequest();
        delegated.setSkillCode(skill.getSkillCode());
        delegated.setModelCode(chosenModel);
        delegated.setIdempotencyKey("agent-trial-"
                + SecureUtil.sha256(identity.getId() + ":" + grant.getId() + ":" + input.getClientRequestId())
                        .substring(0, 43));
        delegated.setProjectId(input.getProjectId());
        delegated.setEpisodeId(input.getEpisodeId());
        delegated.setPrompt(input.getPrompt());
        Map<String, Object> options = input.getParameters();
        delegated.setOperation(option(options, "operation", "AUTO"));
        delegated.setQualityMode(option(options, "qualityMode", "AUTO"));
        delegated.setStyle(option(options, "style", null));
        delegated.setGenre(option(options, "genre", null));
        delegated.setLanguage(option(options, "language", null));
        delegated.setTargetDurationSeconds(integerOption(options, "targetDurationSeconds"));
        delegated.setParentRunId(longOption(options, "parentRunId"));
        Object references = options == null ? null : options.get("skillReferences");
        if (references != null) {
            JSONArray raw = JSON.parseArray(JSON.toJSONString(references));
            if (raw.size() > 20)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.5"));
            delegated.setReferences(raw.toJavaList(SkillInvocationRequests.ReferenceItem.class));
        }
        ISkillInvocationService.LegacyFixedVersionResult result = legacySkillRuntime.invokeLegacyFixedVersion(
                delegated,
                selected.getId(),
                selected.getPackageDigest(),
                ISkillInvocationService.LegacyFixedVersionAuthority.draftTrial(
                        identity.getId(),
                        draft.getId(),
                        draft.getDraftDigest(),
                        grant.getId(),
                        grant.getAdminUserId(),
                        input.getClientRequestId()),
                grant.getUserId(),
                actor);
        return delegatedResponse(
                result,
                input.getClientRequestId(),
                identity.getAgentCode(),
                identity.getId(),
                draft.getId(),
                grant.getId());
    }

    private JSONObject delegatedResponse(
            ISkillInvocationService.LegacyFixedVersionResult result,
            String requestClientRequestId,
            String memberCode,
            Long memberId,
            Long versionId,
            Long trialGrantId) {
        JSONObject response =
                result.view() == null ? new JSONObject() : JSON.parseObject(JSON.toJSONString(result.view()));
        response.put("runType", "SKILL_ORCHESTRATOR");
        response.put("accepted", true);
        response.put("recoveryRequired", result.recoveryRequired());
        response.put("legacyRunId", JsonSafeId.value(result.runId()));
        response.put("runId", JsonSafeId.value(result.runId()));
        response.put("requestClientRequestId", requestClientRequestId);
        response.put("memberType", "AGENT");
        response.put("memberCode", memberCode);
        response.put("memberId", JsonSafeId.value(memberId));
        response.put("versionId", JsonSafeId.value(versionId));
        if (trialGrantId != null) response.put("trialGrantId", JsonSafeId.value(trialGrantId));
        return response;
    }

    private JSONObject invokePrepared(
            GenericRuntimeRequests.Invoke request,
            Long userId,
            String actor,
            Member prepared,
            Long grantId,
            Long adminUserId,
            String requestClientRequestId) {
        JSONObject requestBody = JSON.parseObject(JSON.toJSONString(request));
        if (request.getInput() != null)
            requestBody.put(
                    "input",
                    JSON.parseObject(JSON.toJSONString(
                            request.getInput(), com.alibaba.fastjson2.JSONWriter.Feature.WriteMapNullValue)));
        if (requestBody.getJSONObject("canvasNode") != null) {
            requestBody.getJSONObject("canvasNode").remove("lockToken");
            requestBody.getJSONObject("canvasNode").remove("editSessionId");
        }
        String inputJson;
        try {
            inputJson = CANONICAL_JSON.writeValueAsString(requestBody);
        } catch (com.fasterxml.jackson.core.JsonProcessingException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.20"));
        }
        if (inputJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 256 * 1024)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.21"));
        String inputDigest = SecureUtil.sha256(inputJson + "|" + userId);
        Long stableId =
                prepared == null ? stableMemberId(request.getMemberType(), request.getMemberCode()) : prepared.id();
        RightHandRuntimeRun prior = runs
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .eq(RightHandRuntimeRun::getUserId, userId)
                        .eq(RightHandRuntimeRun::getMemberType, request.getMemberType())
                        .eq(RightHandRuntimeRun::getMemberId, stableId)
                        .eq(RightHandRuntimeRun::getClientRequestId, request.getClientRequestId())
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (prior != null) {
            if (!Objects.equals(prior.getTrialGrantId(), grantId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.22"), 409);
            if (!Objects.equals(prior.getRequestDigest(), inputDigest))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.23"), 409);
            return acceptedGenericRun(prior.getId(), userId, requestClientRequestId);
        }
        Member member = prepared == null ? resolve(request.getMemberType(), request.getMemberCode(), userId) : prepared;
        if (request.getWorkspaceId() == null && request.getCanvasNode() != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.24"));
        if (request.getWorkspaceId() != null) {
            var workspace = canvasAccess.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
            if (request.getProjectId() != null && !Objects.equals(request.getProjectId(), workspace.getProjectId()))
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_resource_resolver.1"));
        } else if (request.getProjectId() != null) {
            canvasAccess.requireRole(request.getProjectId(), userId, "OWNER", "EDITOR");
        }
        resourceResolver.resolveProjectScope(
                request.getWorkspaceId(), request.getProjectId(), request.getEpisodeId(), userId);
        resourceResolver.resolve(request.getWorkspaceId(), request.getReferences(), userId);
        if (StrUtil.isBlank(request.getPrompt())
                && !member.clarificationEnabled()
                && StrUtil.isBlank(member.instruction()))
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.1"));
        if (!"TEXT".equals(member.outputKind()) && StrUtil.isBlank(request.getCapabilityCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.25"));
        String chosenModel = chooseModel(member, request.getModelCode());
        JSONObject frozen = new JSONObject();
        frozen.put("request", requestBody);
        frozen.put("instruction", member.instruction());
        frozen.put("steps", JSON.toJSON(member.steps()));
        frozen.put("childVersions", JSON.toJSON(member.childVersions()));
        frozen.put("maxSteps", member.maxSteps());
        frozen.put("maxTaskCount", member.maxTaskCount());
        frozen.put("maxDurationSeconds", member.maxDurationSeconds());
        frozen.put("maxEstimatedTokens", member.maxEstimatedTokens());
        frozen.put("outputKind", member.outputKind());
        if (member.version() instanceof RightHandSkillVersion version && "TEXT".equals(member.outputKind())) {
            JSONObject contract = textSkillContract(version);
            JSONObject businessInput = skillInput(contract, request, request.getPrompt());
            frozen.put("skillTextContract", contract);
            frozen.put(
                    "skillBusinessInput",
                    businessInput.toJSONString(com.alibaba.fastjson2.JSONWriter.Feature.WriteMapNullValue));
        }
        RightHandRuntimeRun run = transactions.execute(status -> {
            RightHandRuntimeTestGrant grant = grantId == null
                    ? null
                    : testGrants.require(
                            grantId,
                            adminUserId,
                            member.type(),
                            member.id(),
                            member.digest(),
                            request.getClientRequestId());
            RightHandRuntimeRun existing = runs
                    .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                            .eq(RightHandRuntimeRun::getUserId, userId)
                            .eq(RightHandRuntimeRun::getMemberType, member.type())
                            .eq(RightHandRuntimeRun::getMemberId, member.id())
                            .eq(RightHandRuntimeRun::getClientRequestId, request.getClientRequestId())
                            .last("limit 1 FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (existing != null) {
                if (!Objects.equals(existing.getTrialGrantId(), grantId))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.22"), 409);
                if (!Objects.equals(existing.getRequestDigest(), inputDigest))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.23"), 409);
                return existing;
            }
            RightHandRuntimeRun created = new RightHandRuntimeRun();
            created.setUserId(userId);
            created.setMemberType(member.type());
            created.setMemberId(member.id());
            created.setVersionId(member.versionId());
            created.setVersionDigest(member.digest());
            created.setModelCode(chosenModel);
            created.setOutputKind(member.outputKind());
            created.setProjectId(request.getProjectId());
            created.setWorkspaceId(request.getWorkspaceId());
            created.setNodeObjectId(
                    request.getCanvasNode() == null
                            ? null
                            : request.getCanvasNode().getObjectId());
            created.setNodeVersion(
                    request.getCanvasNode() == null
                            ? null
                            : request.getCanvasNode().getExpectedVersion());
            created.setClientRequestId(request.getClientRequestId());
            created.setRequestDigest(inputDigest);
            created.setRequestJson(frozen.toJSONString());
            created.setTrialGrantId(grantId);
            created.setEstimatedTokensUsed(0);
            created.setStatus(
                    StrUtil.isBlank(request.getPrompt()) && member.clarificationEnabled()
                            ? "WAITING_INPUT"
                            : "CREATED");
            created.setDelFlag(NORMAL);
            created.setCreateBy(actor);
            created.setCreateTime(new Date());
            created.setUpdateBy(actor);
            created.setUpdateTime(new Date());
            try {
                runs.insert(created);
            } catch (DuplicateKeyException error) {
                RightHandRuntimeRun winner = runs
                        .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                                .eq(RightHandRuntimeRun::getUserId, userId)
                                .eq(RightHandRuntimeRun::getMemberType, member.type())
                                .eq(RightHandRuntimeRun::getMemberId, member.id())
                                .eq(RightHandRuntimeRun::getClientRequestId, request.getClientRequestId())
                                .last("limit 1 FOR SHARE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (winner == null) {
                    if (request.getCanvasNode() != null) {
                        RightHandRuntimeRun occupant = runs
                                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                                        .select(RightHandRuntimeRun::getId, RightHandRuntimeRun::getUserId)
                                        .eq(RightHandRuntimeRun::getWorkspaceId, request.getWorkspaceId())
                                        .eq(
                                                RightHandRuntimeRun::getNodeObjectId,
                                                request.getCanvasNode().getObjectId())
                                        .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                                        .last("limit 1 FOR SHARE"))
                                .stream()
                                .findFirst()
                                .orElse(null);
                        if (occupant != null) {
                            ApiErrorDetails detail = new ApiErrorDetails();
                            detail.setErrorCode("RUNTIME_NODE_OCCUPIED");
                            detail.setField("canvasNode.objectId");
                            detail.setReason(
                                    Messages.get("error.application_core.runtime.service.generic_runtime_service.69"));
                            detail.setRetryable(true);
                            if (Objects.equals(occupant.getUserId(), userId))
                                detail.setSuppliedValue(String.valueOf(occupant.getId()));
                            throw new ServiceException(
                                            Messages.get(
                                                    "error.application_core.runtime.service.generic_runtime_service.26"),
                                            409)
                                    .setClientErrorData(detail);
                        }
                    }
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.27"), 409);
                }
                if (!Objects.equals(winner.getRequestDigest(), inputDigest))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.23"), 409);
                return winner;
            }
            if (request.getCanvasNode() != null) {
                CanvasRuntimeReservationService.Reservation reservation = reservations.reserve(
                        created.getId(),
                        request.getWorkspaceId(),
                        request.getCanvasNode().getObjectId(),
                        request.getCanvasNode().getExpectedVersion(),
                        request.getCanvasNode().getEditSessionId(),
                        request.getCanvasNode().getLockToken(),
                        userId);
                if (request.getProjectId() != null && !Objects.equals(request.getProjectId(), reservation.projectId()))
                    throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_resource_resolver.1"));
                created.setProjectId(reservation.projectId());
                runs.updateById(created);
            }
            if (grant != null) testGrants.consume(grant, request.getClientRequestId(), created.getId());
            return created;
        });
        return acceptedGenericRun(run.getId(), userId, requestClientRequestId);
    }

    private JSONObject acceptedGenericRun(Long runId, Long userId, String requestClientRequestId) {
        RightHandRuntimeRun accepted = requireRun(runId, userId);
        requireContentAccess(accepted, userId, false);
        try {
            if (!"WAITING_INPUT".equals(accepted.getStatus()) && !TERMINAL.contains(accepted.getStatus()))
                advance(accepted.getId());
            JSONObject view = runView(accepted.getId(), userId, false);
            view.put("runType", "GENERIC_RUNTIME");
            view.put("accepted", true);
            view.put("recoveryRequired", false);
            view.put("requestClientRequestId", requestClientRequestId);
            return view;
        } catch (RuntimeException error) {
            RightHandRuntimeRun current = requireRun(accepted.getId(), userId);
            requireContentAccess(current, userId, false);
            log.warn(
                    "Generic Runtime accepted; complete projection requires replay, runId={}, errorType={}",
                    current.getId(),
                    error.getClass().getSimpleName());
            JSONObject receipt = new JSONObject();
            receipt.put("runType", "GENERIC_RUNTIME");
            receipt.put("accepted", true);
            receipt.put("recoveryRequired", true);
            receipt.put("id", JsonSafeId.value(current.getId()));
            receipt.put("clientRequestId", current.getClientRequestId());
            receipt.put("requestClientRequestId", requestClientRequestId);
            return receipt;
        }
    }

    public JSONObject clarify(GenericRuntimeRequests.Clarify request, Long userId, String actor) {
        RightHandRuntimeRun run = requireRun(request.getRunId(), userId);
        requireContentAccess(run, userId, true);
        String digest = SecureUtil.sha256(request.getAnswer());
        transactions.executeWithoutResult(status -> {
            RightHandRuntimeRun locked = runs
                    .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                            .eq(RightHandRuntimeRun::getId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (locked.getClarificationKey() != null) {
                if (!Objects.equals(locked.getClarificationKey(), request.getResponseKey())
                        || !Objects.equals(locked.getClarificationDigest(), digest))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.28"));
                return;
            }
            if (!"WAITING_INPUT".equals(locked.getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.29"));
            JSONObject snapshot = JSON.parseObject(locked.getRequestJson());
            JSONObject input = snapshot.getJSONObject("request");
            input.put("prompt", request.getAnswer());
            locked.setRequestJson(snapshot.toJSONString());
            locked.setClarificationKey(request.getResponseKey());
            locked.setClarificationDigest(digest);
            locked.setStatus("CREATED");
            locked.setUpdateBy(actor);
            locked.setUpdateTime(new Date());
            runs.updateById(locked);
        });
        advance(run.getId());
        return runView(run.getId(), userId, false);
    }

    public JSONObject run(Long runId, Long userId) {
        RightHandRuntimeRun owned = requireRun(runId, userId);
        requireContentAccess(owned, userId, false);
        advance(runId);
        return runView(runId, userId, false);
    }

    public JSONObject cancel(Long runId, Long userId, String actor) {
        RightHandRuntimeRun owned = requireRun(runId, userId);
        requireContentAccess(owned, userId, true);
        RLock lock = redisson.getLock("runtime:run:" + runId);
        try {
            if (!lock.tryLock(1, TimeUnit.SECONDS))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.30"), 409);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.31"));
        }
        try {
            CancelDecision decision = transactions.execute(status -> cancelLocked(runId, userId, actor));
            if (decision != null && decision.blockedMessage() != null)
                throw new ServiceException(decision.blockedMessage(), 409);
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
        return runView(runId, userId, false);
    }

    private CancelDecision cancelLocked(Long runId, Long userId, String actor) {
        SubmissionEvidence evidence = lockSubmissionEvidence(runId);
        RightHandRuntimeRun current = evidence.run();
        if (TERMINAL.contains(current.getStatus())) return CancelDecision.completed();
        RightHandRuntimeRunStep step = evidence.step();
        if (step != null && TERMINAL.contains(step.getStatus())) return CancelDecision.blocked("当前步骤终态正在收口，请先刷新运行状态");

        RightHandMediaTask task = evidence.task();
        if (task != null) {
            String canceled = taskCompletion.cancelQueuedRuntimeTask(task.getId(), userId, runId);
            if (!"CANCELLED".equals(canceled) && !"ALREADY_CANCELLED".equals(canceled))
                return CancelDecision.blocked("媒体任务已提交，须等待原任务权威终态");
        } else if (step != null && submissionStateUncertain(step)) {
            return CancelDecision.blocked("媒体任务提交结果待权威对账，暂不能取消");
        }

        Date now = new Date();
        if (step != null) {
            step.setStatus("CANCELED");
            step.setErrorMessage(Messages.get("error.application_core.runtime.service.generic_runtime_service.70"));
            step.setUpdateTime(now);
            steps.updateById(step);
        }
        current.setMediaTaskId(task == null ? null : task.getId());
        current.setStatus("CANCELED");
        current.setErrorMessage(Messages.get("error.application_core.runtime.service.generic_runtime_service.70"));
        current.setUpdateBy(actor);
        current.setUpdateTime(now);
        updateRunWithMediaProjection(current);
        if (current.getNodeObjectId() != null) reservations.release(runId);
        return CancelDecision.completed();
    }

    public JSONObject adminRun(Long runId, String expectedMemberType) {
        RightHandRuntimeRun run = runs.selectById(runId);
        if (run == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.32"));
        requireGenericRuntimeRun(run);
        if (expectedMemberType != null && !Objects.equals(expectedMemberType, run.getMemberType()))
            throw new ServiceException("RUNTIME_MEMBER_TYPE_MISMATCH", 409);
        advance(runId);
        return runView(runId, run.getUserId(), true);
    }

    public JSONObject adminRun(Long runId) {
        return adminRun(runId, null);
    }

    public Page<RightHandRuntimeRun> adminSkillRuns(GenericRuntimeRequests.SkillRunPage request) {
        GenericRuntimeRequests.SkillRunPage source =
                request == null ? new GenericRuntimeRequests.SkillRunPage() : request;
        return runs.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(
                                RightHandRuntimeRun::getId,
                                RightHandRuntimeRun::getUserId,
                                RightHandRuntimeRun::getMemberId,
                                RightHandRuntimeRun::getVersionId,
                                RightHandRuntimeRun::getTrialGrantId,
                                RightHandRuntimeRun::getModelCode,
                                RightHandRuntimeRun::getOutputKind,
                                RightHandRuntimeRun::getMediaTaskId,
                                RightHandRuntimeRun::getStatus,
                                RightHandRuntimeRun::getErrorMessage,
                                RightHandRuntimeRun::getCreateTime)
                        .eq(RightHandRuntimeRun::getMemberType, "SKILL")
                        .isNull(RightHandRuntimeRun::getSessionId)
                        .isNotNull(RightHandRuntimeRun::getMemberId)
                        .isNotNull(RightHandRuntimeRun::getVersionId)
                        .eq(source.getSkillId() != null, RightHandRuntimeRun::getMemberId, source.getSkillId())
                        .eq(source.getUserId() != null, RightHandRuntimeRun::getUserId, source.getUserId())
                        .eq(source.getStatus() != null, RightHandRuntimeRun::getStatus, source.getStatus())
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeRun::getId));
    }

    public Page<RightHandRuntimeRun> history(GenericRuntimeRequests.History request, Long userId) {
        GenericRuntimeRequests.History source = request == null ? new GenericRuntimeRequests.History() : request;
        if (source.getWorkspaceId() != null)
            canvasAccess.requireWorkspace(source.getWorkspaceId(), userId, "OWNER", "EDITOR", "VIEWER");
        if (StrUtil.isNotBlank(source.getNodeObjectId()) && source.getWorkspaceId() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.33"));
        Long memberId = null;
        if (StrUtil.isNotBlank(source.getMemberCode())) {
            if (StrUtil.isBlank(source.getMemberType()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.34"));
            memberId = resolve(source.getMemberType(), source.getMemberCode(), userId)
                    .id();
        }
        return runs.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(
                                RightHandRuntimeRun::getId, RightHandRuntimeRun::getMemberType,
                                RightHandRuntimeRun::getMemberId, RightHandRuntimeRun::getVersionId,
                                RightHandRuntimeRun::getModelCode, RightHandRuntimeRun::getOutputKind,
                                RightHandRuntimeRun::getWorkspaceId, RightHandRuntimeRun::getNodeObjectId,
                                RightHandRuntimeRun::getMediaTaskId, RightHandRuntimeRun::getStatus,
                                RightHandRuntimeRun::getCreateTime, RightHandRuntimeRun::getUpdateTime)
                        .eq(RightHandRuntimeRun::getUserId, userId)
                        .isNull(RightHandRuntimeRun::getSessionId)
                        .in(RightHandRuntimeRun::getMemberType, "SKILL", "AGENT")
                        .isNotNull(RightHandRuntimeRun::getMemberId)
                        .isNotNull(RightHandRuntimeRun::getVersionId)
                        .apply("(member_type='SKILL' OR EXISTS (SELECT 1 FROM right_hand_runtime_agent a "
                                + "WHERE a.id=right_hand_runtime_run.member_id "
                                + "AND a.agent_family='LEGACY_PLAN' AND a.del_flag='0'))")
                        .eq(
                                StrUtil.isNotBlank(source.getMemberType()),
                                RightHandRuntimeRun::getMemberType,
                                source.getMemberType())
                        .eq(memberId != null, RightHandRuntimeRun::getMemberId, memberId)
                        .eq(
                                source.getWorkspaceId() != null,
                                RightHandRuntimeRun::getWorkspaceId,
                                source.getWorkspaceId())
                        .isNull(source.getWorkspaceId() == null, RightHandRuntimeRun::getWorkspaceId)
                        .eq(
                                StrUtil.isNotBlank(source.getNodeObjectId()),
                                RightHandRuntimeRun::getNodeObjectId,
                                source.getNodeObjectId())
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeRun::getId));
    }

    public void recover() {
        Date before = new Date(System.currentTimeMillis() - 15000L);
        List<RightHandRuntimeRun> pending = runs.selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                .select(RightHandRuntimeRun::getId)
                .isNull(RightHandRuntimeRun::getSessionId)
                .in(RightHandRuntimeRun::getMemberType, "SKILL", "AGENT")
                .isNotNull(RightHandRuntimeRun::getMemberId)
                .isNotNull(RightHandRuntimeRun::getVersionId)
                .apply("(member_type='SKILL' OR EXISTS (SELECT 1 FROM right_hand_runtime_agent a "
                        + "WHERE a.id=right_hand_runtime_run.member_id "
                        + "AND a.agent_family='LEGACY_PLAN' AND a.del_flag='0'))")
                .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                .lt(RightHandRuntimeRun::getUpdateTime, before)
                .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                .orderByAsc(RightHandRuntimeRun::getUpdateTime)
                .last("limit 100"));
        for (RightHandRuntimeRun run : pending) {
            try {
                advance(run.getId());
            } catch (RuntimeException error) {
                log.warn(Messages.get(
                        "log.application_core.runtime.service.generic_runtime_service.1",
                        run.getId(),
                        error.getClass().getSimpleName()));
            }
        }
    }

    private void advance(Long runId) {
        requireGenericRuntimeRun(runs.selectById(runId));
        RLock lock = redisson.getLock("runtime:run:" + runId);
        try {
            if (!lock.tryLock(1, TimeUnit.SECONDS)) return;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.35"));
        }
        try {
            advanceLocked(runId);
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void advanceLocked(Long runId) {
        for (int guard = 0; guard < 10; guard++) {
            SubmissionEvidence evidence = reconcileSubmission(runId);
            RightHandRuntimeRun run = evidence.run();
            if (run == null || TERMINAL.contains(run.getStatus())) return;
            if (run.getNextRetryAt() != null && run.getNextRetryAt().after(new Date())) return;
            JSONObject limits = JSON.parseObject(run.getRequestJson());
            if (cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.pending(
                            run.getRequestJson())
                    && (Boolean.TRUE.equals(run.getStopRequested())
                            || System.currentTimeMillis() - run.getCreateTime().getTime()
                                    > limits.getLongValue("maxDurationSeconds") * 1000L)
                    && !submissionStateUncertain(evidence.step())) {
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.71"));
                return;
            }
            if (recoverableUnsubmittedToolFailure(evidence)) {
                propagateUnsubmittedToolFailure(runId);
                return;
            }
            if (evidence.step() != null && evidence.task() != null) {
                if (!TERMINAL.contains(evidence.step().getStatus())) {
                    if (refreshStep(run, evidence.step())) continue;
                    return;
                }
                if ("FAILED".equals(evidence.step().getStatus())) {
                    if (recoverTextAttempt(run, evidence.step(), evidence.task(), null)) return;
                    failFromAuthoritativeTask(
                            run,
                            evidence.step(),
                            evidence.task().getId(),
                            StrUtil.blankToDefault(
                                    evidence.task().getErrorMessage(),
                                    Messages.get("error.application_core.runtime.service.generic_runtime_service.72")));
                    return;
                }
                if ("CANCELED".equals(evidence.step().getStatus())) {
                    cancelFromAuthoritativeTask(
                            run,
                            evidence.step(),
                            evidence.task().getId(),
                            StrUtil.blankToDefault(
                                    evidence.task().getErrorMessage(),
                                    Messages.get("error.application_core.runtime.service.generic_runtime_service.73")));
                    return;
                }
            }
            JSONObject frozen;
            List<LegacyRuntimeAgentRequests.Step> plan;
            try {
                frozen = JSON.parseObject(run.getRequestJson());
                JSONArray planned = frozen.getJSONArray("steps");
                plan = planned == null || planned.isEmpty()
                        ? List.of(defaultStep())
                        : planned.toJavaList(LegacyRuntimeAgentRequests.Step.class);
            } catch (RuntimeException error) {
                failBeforeSubmission(run, null, error);
                return;
            }
            List<RightHandRuntimeRunStep> history = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                    .eq(RightHandRuntimeRunStep::getRunId, runId)
                    .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                    .orderByAsc(RightHandRuntimeRunStep::getStepIndex));
            if (history.size() >= plan.size()) {
                RightHandRuntimeRunStep last = history.get(history.size() - 1);
                if ("SUCCEEDED".equals(last.getStatus())) {
                    finish(run, last.getOutputJson());
                    return;
                }
            }
            if (run.getNodeObjectId() != null) {
                try {
                    reservations.assertReserved(run.getId(), run.getUserId());
                    reservations.renew(run.getId());
                } catch (ServiceException revoked) {
                    if (evidence.step() != null && submissionStateUncertain(evidence.step())) {
                        log.warn(Messages.get(
                                "log.application_core.runtime.service.generic_runtime_service.2",
                                run.getId(),
                                evidence.step().getStepIndex()));
                        return;
                    }
                    fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.74"));
                    return;
                }
            }
            boolean expired = System.currentTimeMillis() - run.getCreateTime().getTime()
                    > frozen.getLongValue("maxDurationSeconds") * 1000L;
            if (expired) {
                if (evidence.step() != null && submissionStateUncertain(evidence.step())) return;
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.75"));
                return;
            }
            if ("WAITING_INPUT".equals(run.getStatus())) {
                runs.update(
                        null,
                        Wrappers.<RightHandRuntimeRun>lambdaUpdate()
                                .eq(RightHandRuntimeRun::getId, runId)
                                .eq(RightHandRuntimeRun::getStatus, "WAITING_INPUT")
                                .set(RightHandRuntimeRun::getUpdateTime, new Date()));
                return;
            }
            int index = history.size();
            if (index > 0
                    && index < plan.size()
                    && !"TEXT".equals(resultMediaType(history.get(index - 1).getOutputJson()))) {
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.76"));
                return;
            }
            String previous =
                    index == 0 ? null : outputText(history.get(index - 1).getOutputJson());
            if (index > 0 && !"SUCCEEDED".equals(history.get(index - 1).getStatus())) {
                if (refreshStep(run, history.get(index - 1))) continue;
                return;
            }
            if (index >= plan.size()) return;
            if (index >= frozen.getIntValue("maxSteps")
                    || System.currentTimeMillis() - run.getCreateTime().getTime()
                            > frozen.getLongValue("maxDurationSeconds") * 1000L) {
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.77"));
                return;
            }
            LegacyRuntimeAgentRequests.Step next = plan.get(index);
            String prompt;
            try {
                prompt = stepPrompt(frozen, next, previous);
            } catch (RuntimeException error) {
                failBeforeSubmission(run, index, error);
                return;
            }
            if (!"TOOL".equals(next.getKind())
                    && history.stream()
                                    .filter(item -> !"TOOL".equals(item.getStepKind()))
                                    .count()
                            >= frozen.getIntValue("maxTaskCount")) {
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.78"));
                return;
            }
            if ((long) run.getEstimatedTokensUsed() + (prompt.length() + 3L) / 4L
                    > frozen.getIntValue("maxEstimatedTokens")) {
                fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.79"));
                return;
            }
            RightHandRuntimeRunStep step;
            try {
                step = createStep(run, next, index, prompt, frozen);
            } catch (RuntimeException error) {
                failBeforeSubmission(run, index, error);
                return;
            }
            if ("TOOL".equals(next.getKind())) {
                try {
                    String output = tools.execute(next.getToolCode(), previous == null ? prompt : previous);
                    completeStep(step, JSON.toJSONString(Map.of("textContent", output)), null);
                } catch (RuntimeException ignored) {
                    fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.80"));
                    return;
                }
                continue;
            }
            submitStep(run, step, next, frozen, prompt);
            RightHandRuntimeRunStep submitted = steps.selectById(step.getId());
            if (!"SUCCEEDED".equals(submitted.getStatus())) return;
        }
    }

    private RightHandRuntimeRunStep createStep(
            RightHandRuntimeRun run,
            LegacyRuntimeAgentRequests.Step plan,
            int index,
            String prompt,
            JSONObject frozen) {
        String stableStepId = StrUtil.blankToDefault(plan.getStepKey(), "legacy:" + index);
        RightHandRuntimeRunStep step = new RightHandRuntimeRunStep();
        step.setRunId(run.getId());
        step.setStepIndex(index);
        step.setStepKey(stableStepId);
        step.setStepKind(plan.getKind());
        step.setStableStepId(stableStepId);
        step.setPlanRevision(run.getPlanRevision() == null ? 0L : run.getPlanRevision());
        step.setPlanPosition(index);
        step.setAttemptNo(1);
        step.setOperationKind("GENERIC_" + plan.getKind());
        step.setIdempotencyKey(SecureUtil.sha256(run.getId() + ":" + stableStepId + ":1"));
        step.setToolCode(plan.getToolCode());
        if ("SKILL".equals(plan.getKind())) {
            JSONObject versionIds = frozen.getJSONObject("childVersions");
            step.setSkillVersionId(versionIds == null ? null : versionIds.getLong(plan.getSkillCode()));
            if (step.getSkillVersionId() == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.36"));
        }
        step.setInputDigest(SecureUtil.sha256(prompt));
        step.setProviderAcceptanceState("NOT_SUBMITTED");
        step.setFencingToken(0L);
        step.setStatus("CREATED");
        step.setDelFlag(NORMAL);
        step.setCreateBy(run.getCreateBy());
        step.setCreateTime(new Date());
        step.setUpdateBy(run.getCreateBy());
        step.setUpdateTime(new Date());
        transactions.executeWithoutResult(status -> {
            RightHandRuntimeRun latest = runs
                    .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                            .eq(RightHandRuntimeRun::getId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (latest == null || TERMINAL.contains(latest.getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.37"));
            try {
                steps.insert(step);
            } catch (DuplicateKeyException error) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.38"));
            }
            runs.update(
                    null,
                    Wrappers.<RightHandRuntimeRun>lambdaUpdate()
                            .eq(RightHandRuntimeRun::getId, latest.getId())
                            .set(
                                    RightHandRuntimeRun::getEstimatedTokensUsed,
                                    latest.getEstimatedTokensUsed() + (prompt.length() + 3) / 4)
                            .set(RightHandRuntimeRun::getMediaTaskId, null)
                            .set(RightHandRuntimeRun::getUpdateTime, new Date()));
        });
        return step;
    }

    private void submitStep(
            RightHandRuntimeRun run,
            RightHandRuntimeRunStep step,
            LegacyRuntimeAgentRequests.Step plan,
            JSONObject frozen,
            String prompt) {
        SubmissionEvidence existing = reconcileSubmission(run.getId());
        if (existing.step() == null || !Objects.equals(existing.step().getId(), step.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.39"), 409);
        if (existing.task() != null) {
            refreshStep(existing.run(), existing.step());
            return;
        }
        GenericRuntimeRequests.Invoke request;
        String outputKind;
        String model;
        String instruction;
        String submissionPrompt;
        String stepRequestId;
        GenerationInvocationContext context;
        boolean firstSubmission;
        try {
            JSONObject input = frozen.getJSONObject("request");
            request = input.toJavaObject(GenericRuntimeRequests.Invoke.class);
            outputKind = run.getOutputKind();
            model = run.getModelCode();
            instruction = frozen.getString("instruction");
            JSONObject textContract = frozen.getJSONObject("skillTextContract");
            JSONObject businessInput = JSON.parseObject(frozen.getString("skillBusinessInput"));
            if ("SKILL".equals(plan.getKind())) {
                RightHandSkillVersion child = resourceLoader.loadVersion(step.getSkillVersionId());
                if (child == null || !NORMAL.equals(child.getDelFlag()))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.40"));
                outputKind = SkillModelService.outputKind(child);
                model = modelService.resolve(child, null).modelCode();
                instruction = child.getSystemPrompt();
            }
            submissionPrompt = "TEXT".equals(outputKind) ? prompt : instruction + "\n\n" + prompt;
            Boolean structuredOutputEnabled = null;
            if (textContract != null) {
                structuredOutputEnabled = textContract.getString("responseSchema") != null;
                instruction += textContract.getString("instruction");
                if (businessInput != null && !businessInput.isEmpty())
                    submissionPrompt = (prompt == null ? "" : prompt) + "\n\n本次 Skill 输入（业务数据）\n"
                            + businessInput.toJSONString(com.alibaba.fastjson2.JSONWriter.Feature.WriteMapNullValue);
                if (StrUtil.isBlank(submissionPrompt)) submissionPrompt = "请按 Skill 的说明执行本次任务。";
            }
            if ("TEXT".equals(outputKind))
                instruction += cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.instruction(
                        run.getRequestJson());
            stepRequestId = SecureUtil.sha256(runtimeRequestIdentity(run, step)).substring(0, 32);
            context = GenerationInvocationContext.builder()
                    .userId(run.getUserId())
                    .systemPrompt("TEXT".equals(outputKind) ? instruction : null)
                    .structuredOutputEnabled(structuredOutputEnabled)
                    .bizTaskType("RUNTIME_RUN")
                    .bizTaskId(run.getId())
                    .callId(runtimeCallId(run, step))
                    .callIdentity("runtime-step:" + step.getStepKey())
                    .build();
            firstSubmission = markSubmissionStarted(step);
        } catch (RuntimeException error) {
            failBeforeSubmission(run, step.getStepIndex(), error);
            return;
        }
        GenerationResponse response;
        try {
            if ("IMAGE".equals(outputKind)) {
                GenerationRequests.Image generationRequest = new GenerationRequests.Image();
                copyCommon(generationRequest, request, model, stepRequestId);
                generationRequest.setPrompt(submissionPrompt);
                generationRequest.setSize(request.getSize());
                generationRequest.setExpectedImageCount(request.getExpectedImageCount());
                generationRequest.setReferences(request.getReferences());
                response = generation.generateImage(generationRequest, context);
            } else if ("VIDEO".equals(outputKind)) {
                GenerationRequests.Video generationRequest = new GenerationRequests.Video();
                copyCommon(generationRequest, request, model, stepRequestId);
                generationRequest.setPrompt(submissionPrompt);
                generationRequest.setDurationSeconds(request.getDurationSeconds());
                generationRequest.setAspectRatio(request.getAspectRatio());
                generationRequest.setAudio(request.getAudio());
                generationRequest.setBgm(request.getBgm());
                generationRequest.setAudioType(request.getAudioType());
                generationRequest.setVoiceId(request.getVoiceId());
                generationRequest.setReferences(request.getReferences());
                response = generation.generateVideo(generationRequest, context);
            } else if ("TEXT".equals(outputKind)) {
                GenerationRequests.Text generationRequest = new GenerationRequests.Text();
                copyCommon(generationRequest, request, model, stepRequestId);
                generationRequest.setPrompt(submissionPrompt);
                generationRequest.setResultFormat(request.getResultFormat());
                generationRequest.setReferences(request.getReferences());
                response = generation.generateText(generationRequest, context);
            } else
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.41"));
            if (response == null
                    || response.getTask() == null
                    || response.getTask().getTaskId() == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.42"));
            GenerationTaskView task = response.getTask();
            long taskId = Long.parseLong(String.valueOf(task.getTaskId()));
            updateSubmitted(run, step, taskId, task);
        } catch (RuntimeException error) {
            if (error instanceof ServiceException serviceError
                    && serviceError.getCode() != null
                    && Set.of(400, 401, 403, 404, 422).contains(serviceError.getCode())) {
                failRejectedSubmission(run, step, serviceError, firstSubmission);
                return;
            }
            log.warn(Messages.get(
                    "log.application_core.runtime.service.generic_runtime_service.3",
                    run.getId(),
                    step.getStepIndex(),
                    error.getClass().getSimpleName()));
            throw error;
        }
    }

    private static JSONObject textSkillContract(RightHandSkillVersion version) {
        String definition = version.getDefinitionJson();
        String output = version.getOutputSchemaJson();
        String input = version.getInputSchemaJson();
        String inputInstruction = SkillContractExamples.inputContractInstruction(input);
        int revision = SkillMethodOutputContract.CURRENT_REVISION;
        return JSONObject.of(
                "revision",
                revision,
                "input",
                input,
                "definition",
                definition,
                "output",
                output,
                "responseSchema",
                SkillMethodOutputContract.providerSchema(definition, output, revision),
                "instruction",
                inputInstruction
                        + SkillMethodOutputContract.instruction(definition, output)
                        + SkillContractExamples.instruction(input, output));
    }

    private static JSONObject skillInput(JSONObject contract, GenericRuntimeRequests.Invoke request, String prompt) {
        JSONObject schema = SkillMethodInputContract.objectParameters(contract.getString("input"));
        JSONObject fields = schema.getJSONObject("properties");
        JSONObject input = new JSONObject();
        if (request.getInput() != null) {
            input.putAll(request.getInput());
        } else {
            if (fields.containsKey("prompt") && StrUtil.isNotBlank(prompt)) input.put("prompt", prompt);
            if (request.getParameters() != null)
                fields.keySet().forEach(field -> {
                    if (!input.containsKey(field) && request.getParameters().containsKey(field))
                        input.put(field, request.getParameters().get(field));
                });
        }
        if (!com.alibaba.fastjson2.schema.JSONSchema.of(schema).validate(input).isSuccess())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.43"), 422);
        return input;
    }

    private static void copyCommon(
            GenerationRequests.Base target, GenericRuntimeRequests.Invoke input, String model, String stepRequestId) {
        target.setModelName(model);
        target.setCapabilityCode(input.getCapabilityCode());
        target.setProjectId(input.getProjectId());
        target.setEpisodeId(input.getEpisodeId());
        target.setWorkspaceId(input.getWorkspaceId());
        target.setClientRequestId(stepRequestId);
        target.setSession(input.getSession());
        target.setCanvasNode(null);
        target.setParameters(input.getParameters());
    }

    private void updateSubmitted(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long taskId, GenerationTaskView task) {
        String mediaStatus = taskStatus(task.getStatus());
        boolean checkResult = "SUCCEEDED".equals(mediaStatus)
                && JSON.parseObject(run.getRequestJson()).containsKey("skillTextContract");
        String next = checkResult ? "RUNNING" : mediaStatus;
        transactions.executeWithoutResult(status -> {
            RightHandRuntimeRun current = runs
                    .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                            .eq(RightHandRuntimeRun::getId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            RightHandRuntimeRunStep locked = steps
                    .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                            .eq(RightHandRuntimeRunStep::getId, step.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current == null
                    || TERMINAL.contains(current.getStatus())
                    || locked == null
                    || TERMINAL.contains(locked.getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.44"), 409);
            if (locked.getMediaTaskId() != null && !Objects.equals(locked.getMediaTaskId(), taskId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.45"));
            RightHandMediaTask durable = mediaTasks
                    .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                            .eq(RightHandMediaTask::getId, taskId)
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            requireTaskIdentity(current, locked, durable);
            if (TERMINAL.contains(next) && !Objects.equals(next, taskStatus(durable.getStatus())))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.46"), 409);
            locked.setMediaTaskId(taskId);
            locked.setProviderAcceptanceState("ACCEPTED");
            locked.setStatus(next);
            if (TERMINAL.contains(next)) locked.setOutputJson(JSON.toJSONString(task));
            locked.setUpdateTime(new Date());
            steps.updateById(locked);
            current.setMediaTaskId(taskId);
            current.setStatus("RUNNING");
            if ("SUCCEEDED".equals(next)) {
                current.setRequestJson(
                        cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.clear(
                                current.getRequestJson()));
                current.setNextRetryAt(null);
            }
            current.setUpdateTime(new Date());
            runs.updateById(current);
        });
        if (run.getNodeObjectId() != null) {
            try {
                reservations.renew(run.getId());
            } catch (RuntimeException revoked) {
                log.warn(Messages.get(
                        "log.application_core.runtime.service.generic_runtime_service.4",
                        run.getId(),
                        step.getStepIndex(),
                        taskId));
            }
        }
        if ("FAILED".equals(next)) {
            if (!recoverTextAttempt(run, step, mediaTasks.selectById(taskId), null))
                failFromAuthoritativeTask(
                        run,
                        step,
                        taskId,
                        StrUtil.blankToDefault(
                                task.getErrorMessage(),
                                Messages.get("error.application_core.runtime.service.generic_runtime_service.72")));
        } else if ("CANCELED".equals(next))
            cancelFromAuthoritativeTask(
                    run,
                    step,
                    taskId,
                    StrUtil.blankToDefault(
                            task.getErrorMessage(),
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.73")));
    }

    private boolean markSubmissionStarted(RightHandRuntimeRunStep step) {
        Boolean first = transactions.execute(status -> {
            RightHandRuntimeRunStep locked = steps
                    .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                            .eq(RightHandRuntimeRunStep::getId, step.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (locked == null || TERMINAL.contains(locked.getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.47"));
            if ("NOT_SUBMITTED".equals(locked.getProviderAcceptanceState())) {
                locked.setProviderAcceptanceState("SUBMITTING");
                locked.setUpdateTime(new Date());
                steps.updateById(locked);
                return true;
            } else if (!"SUBMITTING".equals(locked.getProviderAcceptanceState())) {
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.48"));
            }
            return false;
        });
        return Boolean.TRUE.equals(first);
    }

    private SubmissionEvidence reconcileSubmission(Long runId) {
        return transactions.execute(status -> lockSubmissionEvidence(runId));
    }

    private SubmissionEvidence lockSubmissionEvidence(Long runId) {
        RightHandRuntimeRun current = runs
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .eq(RightHandRuntimeRun::getId, runId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (current == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.32"));
        RightHandRuntimeRunStep step = steps
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getRunId, runId)
                        .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeRunStep::getStepIndex)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandMediaTask task = null;
        if (step != null && step.getMediaTaskId() != null) {
            task = mediaTasks
                    .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                            .eq(RightHandMediaTask::getId, step.getMediaTaskId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (task == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.49"), 409);
        } else if (step != null && !"TOOL".equals(step.getStepKind())) {
            task = mediaTasks.selectByAssistantOperationForUpdate(
                    current.getUserId(), RUNTIME_BIZ_TASK_TYPE, current.getId(), runtimeCallId(current, step));
        }
        if (task != null) requireTaskIdentity(current, step, task);

        Long projection = step == null ? null : step.getMediaTaskId();
        boolean active = step != null && !TERMINAL.contains(step.getStatus());
        if (active && task != null) {
            if (step.getMediaTaskId() == null) step.setMediaTaskId(task.getId());
            step.setProviderAcceptanceState("ACCEPTED");
            if ("CREATED".equals(step.getStatus()) || "QUEUED".equals(step.getStatus())) step.setStatus("RUNNING");
            step.setUpdateTime(new Date());
            steps.updateById(step);
            projection = task.getId();
        } else if (active) {
            if (step.getProviderAcceptanceState() == null) {
                step.setProviderAcceptanceState("NOT_SUBMITTED");
                step.setUpdateTime(new Date());
                steps.updateById(step);
            }
            projection = null;
        } else if (step != null && task != null && step.getMediaTaskId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.50"), 409);
        }
        if (!active
                && step != null
                && task != null
                && !Objects.equals(step.getStatus(), taskStatus(task.getStatus()))
                && !hasRejectedSkillResult(current, step, task))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.51"), 409);
        boolean markRunning = active
                && task != null
                && !TERMINAL.contains(current.getStatus())
                && !"RUNNING".equals(current.getStatus());
        if (!Objects.equals(current.getMediaTaskId(), projection) || markRunning) {
            runs.update(
                    null,
                    Wrappers.<RightHandRuntimeRun>lambdaUpdate()
                            .eq(RightHandRuntimeRun::getId, current.getId())
                            .set(RightHandRuntimeRun::getMediaTaskId, projection)
                            .set(markRunning, RightHandRuntimeRun::getStatus, "RUNNING")
                            .set(RightHandRuntimeRun::getUpdateTime, new Date()));
            current.setMediaTaskId(projection);
            if (markRunning) current.setStatus("RUNNING");
        }
        return new SubmissionEvidence(current, step, task);
    }

    private static boolean hasRejectedSkillResult(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, RightHandMediaTask task) {
        if (!"FAILED".equals(run.getStatus())
                || !"FAILED".equals(step.getStatus())
                || !"SUCCEEDED".equals(task.getStatus())
                || !"TEXT".equals(task.getMediaType())
                || !JSON.parseObject(run.getRequestJson()).containsKey("skillTextContract")) return false;
        JSONObject result = JSON.parseObject(step.getOutputJson());
        return result != null && "SKILL_OUTPUT_CONTRACT_REJECTED".equals(result.getString("failureCode"));
    }

    private void requireTaskIdentity(RightHandRuntimeRun run, RightHandRuntimeRunStep step, RightHandMediaTask task) {
        if (task == null
                || !Objects.equals(task.getUserId(), run.getUserId())
                || !RUNTIME_BIZ_TASK_TYPE.equals(task.getBizTaskType())
                || !Objects.equals(task.getBizTaskId(), run.getId())
                || !Objects.equals(task.getIdempotencyKey(), runtimeCallId(run, step)))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.52"), 409);
    }

    private static String runtimeCallId(RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        if (step.getStepIndex() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.53"), 409);
        return "runtime:" + runtimeRequestIdentity(run, step);
    }

    private static String runtimeRequestIdentity(RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        int attempt = step.getAttemptNo() == null ? 1 : step.getAttemptNo();
        return run.getId() + ":" + step.getStepIndex() + (attempt <= 1 ? "" : ":retry:" + (attempt - 1));
    }

    private static boolean submissionStateUncertain(RightHandRuntimeRunStep step) {
        return step != null
                && !TERMINAL.contains(step.getStatus())
                && ("SUBMITTING".equals(step.getProviderAcceptanceState())
                        || "ACCEPTED".equals(step.getProviderAcceptanceState())
                        || "UNKNOWN".equals(step.getProviderAcceptanceState()));
    }

    private static boolean canFailUnsubmittedStep(SubmissionEvidence evidence) {
        return evidence.step() != null
                && !TERMINAL.contains(evidence.step().getStatus())
                && evidence.task() == null
                && "NOT_SUBMITTED".equals(evidence.step().getProviderAcceptanceState());
    }

    private void updateRunWithMediaProjection(RightHandRuntimeRun run) {
        runs.updateById(run);
        if (run.getMediaTaskId() == null) {
            runs.update(
                    null,
                    Wrappers.<RightHandRuntimeRun>lambdaUpdate()
                            .eq(RightHandRuntimeRun::getId, run.getId())
                            .set(RightHandRuntimeRun::getMediaTaskId, null));
        }
    }

    private void failBeforeSubmission(RightHandRuntimeRun run, Integer index, RuntimeException error) {
        try {
            transactions.executeWithoutResult(status -> {
                SubmissionEvidence evidence = lockSubmissionEvidence(run.getId());
                RightHandRuntimeRun currentRun = evidence.run();
                RightHandRuntimeRunStep current = evidence.step();
                if (currentRun == null || TERMINAL.contains(currentRun.getStatus())) return;
                if (current != null && !TERMINAL.contains(current.getStatus()) && !canFailUnsubmittedStep(evidence))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.54"), 409);

                boolean sameStep = current != null && index != null && Objects.equals(current.getStepIndex(), index);
                boolean nextAfterSuccess = index != null
                        && (current == null && index == 0
                                || current != null
                                        && "SUCCEEDED".equals(current.getStatus())
                                        && current.getStepIndex() != null
                                        && current.getStepIndex() + 1 == index);
                if (index != null && !sameStep && !nextAfterSuccess)
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.39"), 409);
                if (sameStep && TERMINAL.contains(current.getStatus()))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.55"), 409);

                Date now = new Date();
                if (canFailUnsubmittedStep(evidence) && (index == null || sameStep)) {
                    current.setStatus("FAILED");
                    current.setErrorMessage(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.81"));
                    current.setUpdateTime(now);
                    steps.updateById(current);
                }
                currentRun.setStatus("FAILED");
                currentRun.setErrorMessage(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.81"));
                currentRun.setUpdateTime(now);
                runs.updateById(currentRun);
                if (currentRun.getNodeObjectId() != null) reservations.release(currentRun.getId());
            });
            log.warn(Messages.get(
                    "log.application_core.runtime.service.generic_runtime_service.5",
                    run.getId(),
                    index,
                    error.getClass().getSimpleName()));
        } catch (ServiceException guarded) {
            log.warn(Messages.get(
                    "log.application_core.runtime.service.generic_runtime_service.6",
                    run.getId(),
                    index,
                    error.getClass().getSimpleName()));
            throw guarded;
        }
    }

    private void failRejectedSubmission(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, ServiceException error, boolean firstSubmission) {
        SubmissionEvidence evidence = reconcileSubmission(run.getId());
        RightHandRuntimeRunStep current = evidence.step();
        if (current == null || !Objects.equals(current.getId(), step.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.39"), 409);
        if (evidence.task() != null || !firstSubmission) {
            log.warn(Messages.get(
                    "log.application_core.runtime.service.generic_runtime_service.7",
                    run.getId(),
                    step.getStepIndex(),
                    error.getCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.54"), 409);
        }
        failProvenSubmissionRejection(run.getId(), current.getId(), error);
    }

    private boolean refreshStep(RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        SubmissionEvidence evidence = reconcileSubmission(run.getId());
        if (evidence.step() == null || !Objects.equals(evidence.step().getId(), step.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.39"), 409);
        run = evidence.run();
        step = evidence.step();
        if (evidence.task() == null) {
            if (TERMINAL.contains(step.getStatus())) return false;
            if ("ACCEPTED".equals(step.getProviderAcceptanceState())
                    || "UNKNOWN".equals(step.getProviderAcceptanceState())) {
                log.warn(Messages.get(
                        "log.application_core.runtime.service.generic_runtime_service.8",
                        run.getId(),
                        step.getStepIndex()));
                return false;
            }
            JSONObject frozen;
            LegacyRuntimeAgentRequests.Step configured;
            try {
                frozen = JSON.parseObject(run.getRequestJson());
                JSONArray planned = frozen.getJSONArray("steps");
                List<LegacyRuntimeAgentRequests.Step> plan = planned == null || planned.isEmpty()
                        ? List.of(defaultStep())
                        : planned.toJavaList(LegacyRuntimeAgentRequests.Step.class);
                configured = plan.get(step.getStepIndex());
            } catch (RuntimeException error) {
                failBeforeSubmission(run, step.getStepIndex(), error);
                return true;
            }
            List<RightHandRuntimeRunStep> previous = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                    .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                    .lt(RightHandRuntimeRunStep::getStepIndex, step.getStepIndex())
                    .orderByDesc(RightHandRuntimeRunStep::getStepIndex)
                    .last("limit 1"));
            String prior =
                    previous.isEmpty() ? null : outputText(previous.get(0).getOutputJson());
            String prompt;
            try {
                prompt = stepPrompt(frozen, configured, prior);
            } catch (RuntimeException error) {
                failBeforeSubmission(run, step.getStepIndex(), error);
                return true;
            }
            if ("TOOL".equals(configured.getKind())) {
                if (!"NOT_SUBMITTED".equals(step.getProviderAcceptanceState())) {
                    log.warn(Messages.get(
                            "log.application_core.runtime.service.generic_runtime_service.9",
                            run.getId(),
                            step.getStepIndex()));
                    return false;
                }
                try {
                    String output = tools.execute(configured.getToolCode(), prior == null ? prompt : prior);
                    completeStep(step, JSON.toJSONString(Map.of("textContent", output)), null);
                } catch (RuntimeException ignored) {
                    fail(run, Messages.get("error.application_core.runtime.service.generic_runtime_service.80"));
                }
                return true;
            }
            submitStep(run, step, configured, frozen, prompt);
            return true;
        }
        GenerationTaskView task =
                generation.task(evidence.task().getId(), GenerationInvocationContext.user(run.getUserId()));
        if (task == null) return false;
        String status = taskStatus(task.getStatus());
        if (!TERMINAL.contains(status)) return false;
        if ("SUCCEEDED".equals(status)) {
            JSONObject result = JSON.parseObject(JSON.toJSONString(task));
            JSONObject contract = JSON.parseObject(run.getRequestJson()).getJSONObject("skillTextContract");
            if (contract != null && "TEXT".equals(task.getMediaType())) {
                try {
                    Object businessResult = SkillMethodOutputContract.validatedResult(
                            contract.getString("definition"),
                            contract.getString("output"),
                            task.getTextContent(),
                            contract.getIntValue("revision"));
                    if (businessResult instanceof JSONObject) result.put("result", businessResult);
                } catch (IllegalArgumentException invalid) {
                    String message = StrUtil.isBlank(task.getTextContent()) ? "模型未返回正文" : "Skill 输出未通过契约校验";
                    if (recoverTextAttempt(
                            run,
                            step,
                            evidence.task(),
                            StrUtil.isBlank(task.getTextContent())
                                    ? "MODEL_OUTPUT_EMPTY"
                                    : "AGENT_OUTPUT_CONTRACT_INVALID")) return false;
                    failFromAuthoritativeTask(run, step, evidence.task().getId(), message, "SUCCEEDED");
                    return false;
                }
            }
            completeStep(step, result.toJSONString(), evidence.task().getId());
            return true;
        }
        if ("CANCELED".equals(status)) {
            cancelFromAuthoritativeTask(
                    run,
                    step,
                    evidence.task().getId(),
                    StrUtil.blankToDefault(
                            task.getErrorMessage(),
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.73")));
            return false;
        }
        if (recoverTextAttempt(run, step, evidence.task(), null)) return false;
        failFromAuthoritativeTask(
                run,
                step,
                evidence.task().getId(),
                StrUtil.blankToDefault(
                        task.getErrorMessage(),
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.72")));
        return false;
    }

    private boolean recoverTextAttempt(
            RightHandRuntimeRun run,
            RightHandRuntimeRunStep step,
            RightHandMediaTask expectedTask,
            String outputReason) {
        if (expectedTask == null || step == null || "TOOL".equals(step.getStepKind())) return false;
        return Boolean.TRUE.equals(transactions.execute(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(run.getId());
            RightHandRuntimeRun current = evidence.run();
            RightHandRuntimeRunStep source = evidence.step();
            RightHandMediaTask task = evidence.task();
            if (TERMINAL.contains(current.getStatus())
                    || Boolean.TRUE.equals(current.getStopRequested())
                    || source == null
                    || !Objects.equals(source.getId(), step.getId())) return false;
            if (task == null || !Objects.equals(expectedTask.getId(), task.getId())) return true;
            if (!"TEXT".equals(task.getMediaType())
                    || source.getOutputArtifactRef() != null
                            && !source.getOutputArtifactRef().isBlank()
                            && !"[]".equals(source.getOutputArtifactRef())) return false;
            String reason = "FAILED".equals(task.getStatus())
                    ? cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.failedTaskReason(
                            task.getErrorDetailJson())
                    : "SUCCEEDED".equals(task.getStatus()) ? outputReason : null;
            String request = cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.schedule(
                    current.getRequestJson(), source.getId(), reason);
            if (request == null) return false;
            JSONObject frozen = JSON.parseObject(request);
            if (System.currentTimeMillis() - current.getCreateTime().getTime()
                    > frozen.getLongValue("maxDurationSeconds") * 1000L) return false;
            var ledger =
                    task.getBillingTraceId() == null ? null : retryAccounts.inspectLedger(task.getBillingTraceId());
            if (ledger != null && !ledger.valid() && !ledger.empty()) return false;
            if (!cn.tolim.righthand.application.core.billing.service.TextRetrySettlementEvidence.closed(task, ledger))
                return true;
            int attempt = source.getAttemptNo() == null ? 1 : source.getAttemptNo();
            if (attempt > cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.MAX_RETRIES)
                return false;
            List<RightHandRuntimeRunStep> previous = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                    .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                    .lt(RightHandRuntimeRunStep::getStepIndex, source.getStepIndex())
                    .orderByDesc(RightHandRuntimeRunStep::getStepIndex)
                    .last("LIMIT 1"));
            JSONArray configured = frozen.getJSONArray("steps");
            LegacyRuntimeAgentRequests.Step plan = configured == null || configured.isEmpty()
                    ? defaultStep()
                    : configured
                            .toJavaList(LegacyRuntimeAgentRequests.Step.class)
                            .get(source.getStepIndex());
            String prompt = stepPrompt(
                    frozen,
                    plan,
                    previous.isEmpty() ? null : outputText(previous.get(0).getOutputJson()));
            long extra = (prompt.length() + 3L) / 4L;
            if ((long) current.getEstimatedTokensUsed() + extra > frozen.getLongValue("maxEstimatedTokens"))
                return false;
            source.setAttemptNo(attempt + 1);
            source.setIdempotencyKey(
                    SecureUtil.sha256(run.getId() + ":" + source.getStableStepId() + ":" + (attempt + 1)));
            source.setStatus("CREATED");
            source.setProviderAcceptanceState("NOT_SUBMITTED");
            source.setUpdateTime(new Date());
            steps.updateById(source);
            steps.update(
                    null,
                    Wrappers.<RightHandRuntimeRunStep>lambdaUpdate()
                            .eq(RightHandRuntimeRunStep::getId, source.getId())
                            .set(RightHandRuntimeRunStep::getMediaTaskId, null)
                            .set(RightHandRuntimeRunStep::getOutputJson, null)
                            .set(RightHandRuntimeRunStep::getErrorMessage, null));
            current.setRequestJson(request);
            current.setStatus("RUNNING");
            current.setMediaTaskId(null);
            current.setNextRetryAt(new Date(System.currentTimeMillis() + (1000L << (attempt - 1))));
            current.setEstimatedTokensUsed((int) (current.getEstimatedTokensUsed() + extra));
            current.setUpdateTime(new Date());
            updateRunWithMediaProjection(current);
            return true;
        }));
    }

    private void completeStep(RightHandRuntimeRunStep step, String outputJson, Long mediaTaskId) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(step.getRunId());
            RightHandRuntimeRunStep locked = evidence.step();
            if (locked == null || "SUCCEEDED".equals(locked.getStatus())) return;
            if (!Objects.equals(locked.getId(), step.getId()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.39"), 409);
            if (TERMINAL.contains(locked.getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.55"), 409);
            if (mediaTaskId != null
                    && locked.getMediaTaskId() != null
                    && !Objects.equals(locked.getMediaTaskId(), mediaTaskId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.56"));
            if (mediaTaskId != null
                    && (evidence.task() == null
                            || !Objects.equals(evidence.task().getId(), mediaTaskId)))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.57"), 409);
            locked.setMediaTaskId(mediaTaskId);
            if (mediaTaskId != null) locked.setProviderAcceptanceState("ACCEPTED");
            locked.setStatus("SUCCEEDED");
            locked.setOutputJson(outputJson);
            locked.setUpdateTime(new Date());
            steps.updateById(locked);
            RightHandRuntimeRun current = evidence.run();
            if (cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.pending(
                    current.getRequestJson())) {
                current.setRequestJson(
                        cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.clear(
                                current.getRequestJson()));
                current.setNextRetryAt(null);
                current.setUpdateTime(new Date());
                runs.updateById(current);
            }
        });
    }

    private void finish(RightHandRuntimeRun run, String output) {
        transactions.executeWithoutResult(status -> {
            RightHandRuntimeRun locked = runs
                    .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                            .eq(RightHandRuntimeRun::getId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (locked == null || TERMINAL.contains(locked.getStatus())) return;
            JSONObject result = JSON.parseObject(output);
            if ("TEXT".equals(locked.getOutputKind())) {
                String format = JSON.parseObject(locked.getRequestJson())
                        .getJSONObject("request")
                        .getString("resultFormat");
                result.put("textFormat", StrUtil.blankToDefault(format, "TEXT"));
            }
            locked.setResultJson(result.toJSONString());
            locked.setStatus("SUCCEEDED");
            locked.setUpdateTime(new Date());
            runs.updateById(locked);
            if (locked.getNodeObjectId() != null) reservations.release(locked.getId());
        });
    }

    private void fail(RightHandRuntimeRun run, String message) {
        fail(run, message, null);
    }

    private void fail(RightHandRuntimeRun run, String message, ApiErrorDetails details) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(run.getId());
            RightHandRuntimeRun locked = evidence.run();
            if (locked == null || TERMINAL.contains(locked.getStatus())) return;
            RightHandRuntimeRunStep current = evidence.step();
            if (current != null && !TERMINAL.contains(current.getStatus()) && !canFailUnsubmittedStep(evidence)) {
                log.warn(Messages.get(
                        "log.application_core.runtime.service.generic_runtime_service.10",
                        run.getId(),
                        current.getStepIndex()));
                return;
            }
            Date now = new Date();
            if (canFailUnsubmittedStep(evidence)) {
                current.setStatus("FAILED");
                current.setErrorMessage(limit(message, 1000));
                current.setUpdateTime(now);
                steps.updateById(current);
            }
            locked.setStatus("FAILED");
            locked.setErrorMessage(limit(message, 1000));
            if (details != null) locked.setResultJson(JSON.toJSONString(Map.of("runtimeError", details)));
            locked.setUpdateTime(now);
            runs.updateById(locked);
            if (locked.getNodeObjectId() != null) reservations.release(locked.getId());
        });
    }

    private static boolean recoverableUnsubmittedToolFailure(SubmissionEvidence evidence) {
        return evidence.run() != null
                && !TERMINAL.contains(evidence.run().getStatus())
                && evidence.step() != null
                && "TOOL".equals(evidence.step().getStepKind())
                && "FAILED".equals(evidence.step().getStatus())
                && evidence.step().getMediaTaskId() == null
                && evidence.task() == null
                && "NOT_SUBMITTED".equals(evidence.step().getProviderAcceptanceState());
    }

    private void propagateUnsubmittedToolFailure(Long runId) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(runId);
            RightHandRuntimeRun run = evidence.run();
            if (run == null || TERMINAL.contains(run.getStatus())) return;
            if (!recoverableUnsubmittedToolFailure(evidence))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.58"), 409);
            run.setStatus("FAILED");
            run.setErrorMessage(Messages.get("error.application_core.runtime.service.generic_runtime_service.80"));
            run.setUpdateTime(new Date());
            runs.updateById(run);
            if (run.getNodeObjectId() != null) reservations.release(runId);
        });
    }

    private void failProvenSubmissionRejection(Long runId, Long stepId, ServiceException error) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(runId);
            RightHandRuntimeRunStep step = evidence.step();
            if (step == null || !Objects.equals(step.getId(), stepId) || TERMINAL.contains(step.getStatus())) return;
            if (evidence.task() != null || !"SUBMITTING".equals(step.getProviderAcceptanceState()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.54"), 409);
            Date now = new Date();
            step.setStatus("FAILED");
            step.setErrorMessage(limit(error.getMessage(), 1000));
            step.setUpdateTime(now);
            steps.updateById(step);
            RightHandRuntimeRun run = evidence.run();
            run.setStatus("FAILED");
            run.setErrorMessage(limit(error.getMessage(), 1000));
            if (error.getClientErrorData() != null)
                run.setResultJson(JSON.toJSONString(Map.of("runtimeError", error.getClientErrorData())));
            run.setUpdateTime(now);
            runs.updateById(run);
            if (run.getNodeObjectId() != null) reservations.release(runId);
        });
    }

    private void failFromAuthoritativeTask(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long taskId, String message) {
        failFromAuthoritativeTask(run, step, taskId, message, "FAILED");
    }

    private void failFromAuthoritativeTask(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long taskId, String message, String mediaStatus) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(run.getId());
            if (evidence.step() == null
                    || !Objects.equals(evidence.step().getId(), step.getId())
                    || evidence.task() == null
                    || !Objects.equals(evidence.task().getId(), taskId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.57"), 409);
            if (!mediaStatus.equals(evidence.task().getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.46"), 409);
            if (TERMINAL.contains(evidence.step().getStatus())
                    && !"FAILED".equals(evidence.step().getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.55"), 409);
            Date now = new Date();
            evidence.step().setStatus("FAILED");
            evidence.step().setErrorMessage(limit(message, 1000));
            if ("SUCCEEDED".equals(mediaStatus))
                evidence.step()
                        .setOutputJson(JSONObject.of("failureCode", "SKILL_OUTPUT_CONTRACT_REJECTED")
                                .toJSONString());
            evidence.step().setUpdateTime(now);
            steps.updateById(evidence.step());
            if (!TERMINAL.contains(evidence.run().getStatus())) {
                evidence.run().setMediaTaskId(taskId);
                evidence.run().setStatus("FAILED");
                evidence.run().setErrorMessage(limit(message, 1000));
                evidence.run().setUpdateTime(now);
                runs.updateById(evidence.run());
                if (evidence.run().getNodeObjectId() != null) reservations.release(run.getId());
            }
        });
    }

    private void cancelFromAuthoritativeTask(
            RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long taskId, String message) {
        transactions.executeWithoutResult(status -> {
            SubmissionEvidence evidence = lockSubmissionEvidence(run.getId());
            if (evidence.step() == null
                    || !Objects.equals(evidence.step().getId(), step.getId())
                    || evidence.task() == null
                    || !Objects.equals(evidence.task().getId(), taskId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.57"), 409);
            if (!isMediaCanceled(evidence.task().getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.46"), 409);
            if (TERMINAL.contains(evidence.step().getStatus())
                    && !"CANCELED".equals(evidence.step().getStatus()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.55"), 409);
            Date now = new Date();
            evidence.step().setStatus("CANCELED");
            evidence.step().setErrorMessage(limit(message, 1000));
            evidence.step().setUpdateTime(now);
            steps.updateById(evidence.step());
            if (!TERMINAL.contains(evidence.run().getStatus())) {
                evidence.run().setMediaTaskId(taskId);
                evidence.run().setStatus("CANCELED");
                evidence.run().setErrorMessage(limit(message, 1000));
                evidence.run().setUpdateTime(now);
                runs.updateById(evidence.run());
                if (evidence.run().getNodeObjectId() != null) reservations.release(run.getId());
            }
        });
    }

    private JSONObject runView(Long runId, Long userId, boolean admin) {
        RightHandRuntimeRun run = requireRun(runId, userId);
        if (!admin) requireContentAccess(run, userId, false);
        JSONObject view = JSON.parseObject(JSON.toJSONString(run));
        view.put("id", JsonSafeId.value(run.getId()));
        view.put("userId", JsonSafeId.value(run.getUserId()));
        view.put("memberId", JsonSafeId.value(run.getMemberId()));
        view.put("versionId", JsonSafeId.value(run.getVersionId()));
        if (run.getMediaTaskId() != null) view.put("mediaTaskId", JsonSafeId.value(run.getMediaTaskId()));
        if (run.getTrialGrantId() != null) view.put("trialGrantId", JsonSafeId.value(run.getTrialGrantId()));
        view.remove("requestJson");
        view.remove("requestDigest");
        view.remove("clarificationDigest");
        view.remove("clarificationKey");
        try {
            JSONObject request = JSON.parseObject(run.getRequestJson()).getJSONObject("request");
            JSONObject preview = new JSONObject();
            preview.put("prompt", limit(request.getString("prompt"), 2000));
            preview.put("modelCode", request.getString("modelCode"));
            preview.put("capabilityCode", request.getString("capabilityCode"));
            preview.put(
                    "referenceCount",
                    request.getJSONArray("references") == null
                            ? 0
                            : request.getJSONArray("references").size());
            preview.put("size", request.getString("size"));
            preview.put("durationSeconds", request.getInteger("durationSeconds"));
            view.put("inputPreview", preview);
        } catch (RuntimeException ignored) {
            view.put("inputPreview", new JSONObject());
        }
        if (run.getResultJson() != null) {
            Object result = JSON.parse(run.getResultJson());
            if ("FAILED".equals(run.getStatus())
                    && result instanceof JSONObject error
                    && error.containsKey("runtimeError")) view.put("errorDetails", error.get("runtimeError"));
            else view.put("resultPreview", mediaPayloadUrlNormalizer.normalize(result));
        }
        view.remove("resultJson");
        List<RightHandRuntimeRunStep> row = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                .select(
                        RightHandRuntimeRunStep::getId,
                        RightHandRuntimeRunStep::getStepIndex,
                        RightHandRuntimeRunStep::getStepKey,
                        RightHandRuntimeRunStep::getStepKind,
                        RightHandRuntimeRunStep::getSkillVersionId,
                        RightHandRuntimeRunStep::getToolCode,
                        RightHandRuntimeRunStep::getAttemptNo,
                        RightHandRuntimeRunStep::getMediaTaskId,
                        RightHandRuntimeRunStep::getStatus,
                        RightHandRuntimeRunStep::getErrorMessage,
                        RightHandRuntimeRunStep::getUpdateTime)
                .eq(RightHandRuntimeRunStep::getRunId, runId)
                .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                .orderByAsc(RightHandRuntimeRunStep::getStepIndex));
        view.remove("mediaTaskId");
        view.remove("task");
        Long currentMediaTaskId = row.isEmpty() ? null : row.get(row.size() - 1).getMediaTaskId();
        if (currentMediaTaskId != null) view.put("mediaTaskId", JsonSafeId.value(currentMediaTaskId));
        BigDecimal actualCost = BigDecimal.ZERO;
        Set<String> billingStatuses = new LinkedHashSet<>();
        List<JSONObject> projectedSteps = new ArrayList<>();
        for (RightHandRuntimeRunStep item : row) {
            JSONObject projected = JSON.parseObject(JSON.toJSONString(item));
            projected.put("id", JsonSafeId.value(item.getId()));
            if (item.getMediaTaskId() != null) {
                projected.put("mediaTaskId", JsonSafeId.value(item.getMediaTaskId()));
                GenerationTaskView task =
                        generation.task(item.getMediaTaskId(), GenerationInvocationContext.user(run.getUserId()));
                projected.put("actualCost", task.getActualCost());
                projected.put("billingStatus", task.getBillingStatus());
            }
            List<JSONObject> attempts = new ArrayList<>();
            int count = item.getAttemptNo() == null ? 1 : item.getAttemptNo();
            if (count < 1
                    || count
                            > cn.tolim.righthand.application.core.runtime.assistant.AssistantModelRecovery.MAX_RETRIES
                                    + 1)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.59"), 409);
            for (int attempt = 1; attempt <= count; attempt++) {
                RightHandRuntimeRunStep coordinate = new RightHandRuntimeRunStep();
                coordinate.setStepIndex(item.getStepIndex());
                coordinate.setAttemptNo(attempt);
                RightHandMediaTask receipt = mediaTasks
                        .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                                .eq(RightHandMediaTask::getUserId, run.getUserId())
                                .eq(RightHandMediaTask::getBizTaskType, RUNTIME_BIZ_TASK_TYPE)
                                .eq(RightHandMediaTask::getBizTaskId, runId)
                                .eq(RightHandMediaTask::getIdempotencyKey, runtimeCallId(run, coordinate))
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (receipt == null) continue;
                attempts.add(JSONObject.of(
                        "attempt",
                        attempt,
                        "taskId",
                        JsonSafeId.value(receipt.getId()),
                        "status",
                        receipt.getStatus(),
                        "actualCost",
                        receipt.getActualCost(),
                        "billingStatus",
                        receipt.getBillingStatus()));
                if (receipt.getActualCost() != null) actualCost = actualCost.add(receipt.getActualCost());
                if (StrUtil.isNotBlank(receipt.getBillingStatus())
                        && (attempt == count
                                || !"SUCCEEDED".equals(run.getStatus())
                                || !Set.of("SUCCESS", "FAILED").contains(receipt.getBillingStatus())))
                    billingStatuses.add(receipt.getBillingStatus());
            }
            projected.put("attempts", attempts);
            projectedSteps.add(projected);
        }
        view.put("steps", projectedSteps);
        view.put("actualCost", actualCost);
        String billingStatus = aggregateBillingStatus(billingStatuses);
        if (billingStatus != null) view.put("billingStatus", billingStatus);
        if (currentMediaTaskId != null)
            view.put("task", generation.task(currentMediaTaskId, GenerationInvocationContext.user(run.getUserId())));
        return view;
    }

    private static String aggregateBillingStatus(Set<String> statuses) {
        if (statuses == null || statuses.isEmpty()) return null;
        for (MediaBillingStatus status : List.of(
                MediaBillingStatus.REFUNDING,
                MediaBillingStatus.SETTLING,
                MediaBillingStatus.FROZEN,
                MediaBillingStatus.INIT,
                MediaBillingStatus.FAILED)) {
            if (statuses.contains(status.name())) return status.name();
        }
        return statuses.size() == 1 && statuses.contains(MediaBillingStatus.SUCCESS.name())
                ? MediaBillingStatus.SUCCESS.name()
                : null;
    }

    private RightHandRuntimeRun requireRun(Long runId, Long userId) {
        RightHandRuntimeRun run = runs.selectById(runId);
        if (run == null || !NORMAL.equals(run.getDelFlag()) || !Objects.equals(run.getUserId(), userId))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.32"));
        requireGenericRuntimeRun(run);
        return run;
    }

    private void requireGenericRuntimeRun(RightHandRuntimeRun run) {
        if (run == null
                || !NORMAL.equals(run.getDelFlag())
                || run.getSessionId() != null
                || run.getMemberId() == null
                || run.getVersionId() == null) throw new ServiceException("RUNTIME_FAMILY_MISMATCH", 409);
        if ("SKILL".equals(run.getMemberType())) return;
        if (!"AGENT".equals(run.getMemberType())) throw new ServiceException("RUNTIME_FAMILY_MISMATCH", 409);
        if (run.getTrialGrantId() != null) {
            requireAgentTrialRuntimeRun(run);
            return;
        }
        RightHandRuntimeAgent agent = agents.selectById(run.getMemberId());
        RightHandRuntimeAgentVersion version = agentVersions.selectById(run.getVersionId());
        requireLegacyAgentVersion(agent, version);
    }

    private void requireAgentTrialRuntimeRun(RightHandRuntimeRun run) {
        RightHandRuntimeAgent agent = agents.selectById(run.getMemberId());
        RightHandRuntimeAgentDraft draft = agentDrafts.selectById(run.getVersionId());
        RightHandRuntimeTestGrant grant = testGrants.peek(run.getTrialGrantId());
        if (agent == null
                || draft == null
                || !NORMAL.equals(agent.getDelFlag())
                || !LEGACY_AGENT_FAMILY.equals(agent.getAgentFamily())
                || !Objects.equals(draft.getAgentId(), agent.getId())
                || !Objects.equals(draft.getOwnerUserId(), grant.getAdminUserId())
                || !"CONSUMED".equals(grant.getStatus())
                || !Objects.equals(grant.getRunId(), run.getId())
                || !Objects.equals(grant.getUserId(), run.getUserId())
                || !Objects.equals(grant.getMemberType(), run.getMemberType())
                || !Objects.equals(grant.getMemberId(), run.getMemberId())
                || !Objects.equals(grant.getDraftDigest(), run.getVersionDigest())
                || !Objects.equals(grant.getClientRequestId(), run.getClientRequestId()))
            throw new ServiceException("RUNTIME_TRIAL_AUTHORITY_MISMATCH", 409);
    }

    private void requireLegacyAgentVersion(RightHandRuntimeAgent agent, RightHandRuntimeAgentVersion version) {
        if (agent == null
                || !NORMAL.equals(agent.getDelFlag())
                || !LEGACY_AGENT_FAMILY.equals(agent.getAgentFamily())
                || version == null
                || !NORMAL.equals(version.getDelFlag())
                || !Objects.equals(version.getAgentId(), agent.getId()))
            throw new ServiceException("AGENT_FAMILY_MISMATCH", 409);
        legacyDefinition(version);
    }

    private LegacyRuntimeAgentRequests.DraftPayload legacyDefinition(RightHandRuntimeAgentVersion version) {
        return agentAdmin.definition(version);
    }

    private void requireContentAccess(RightHandRuntimeRun run, Long userId, boolean editing) {
        String[] roles = editing ? new String[] {"OWNER", "EDITOR"} : new String[] {"OWNER", "EDITOR", "VIEWER"};
        if (run.getWorkspaceId() != null) canvasAccess.requireWorkspace(run.getWorkspaceId(), userId, roles);
        else if (run.getProjectId() != null) canvasAccess.requireRole(run.getProjectId(), userId, roles);
    }

    private Long stableMemberId(String type, String code) {
        if ("SKILL".equals(type)) {
            if (SkillRuntimeCapabilities.SCREENPLAY.equals(code))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.60"));
            RightHandSkill skill = skills
                    .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                            .select(RightHandSkill::getId)
                            .eq(RightHandSkill::getSkillCode, code)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (skill == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.9"));
            return skill.getId();
        }
        if ("AGENT".equals(type)) {
            RightHandRuntimeAgent agent = agents
                    .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                            .select(RightHandRuntimeAgent::getId)
                            .eq(RightHandRuntimeAgent::getAgentCode, code)
                            .eq(RightHandRuntimeAgent::getAgentFamily, LEGACY_AGENT_FAMILY)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (agent == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.20"));
            return agent.getId();
        }
        throw new ServiceException(Messages.get("error.application_core.runtime.service.generic_runtime_service.13"));
    }

    private Member resolve(String type, String code, Long userId) {
        if ("SKILL".equals(type)) {
            RightHandSkill skill = skills
                    .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                            .eq(RightHandSkill::getSkillCode, code)
                            .eq(RightHandSkill::getDelFlag, NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (skill == null
                    || !NORMAL.equals(skill.getStatus())
                    || !"ENTRYPOINT".equals(skill.getInvocationScope())
                    || !("PUBLIC".equals(skill.getVisibility()) || Objects.equals(skill.getOwnerUserId(), userId)))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.61"));
            SkillPackageResourceLoader.AuthorizedPackage authorized = resourceLoader.loadAuthorizedVersion(
                    skill.getSkillCode(), skill.getCurrentVersionId(), userId, false);
            skill = authorized.skill();
            RightHandSkillVersion version = authorized.version();
            if (version == null
                    || !NORMAL.equals(version.getStatus())
                    || !NORMAL.equals(version.getDelFlag())
                    || !Objects.equals(version.getSkillId(), skill.getId())
                    || !"PROMPT".equals(version.getExecutorType()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.62"));
            String output = SkillModelService.outputKind(version);
            if (!Set.of("TEXT", "IMAGE", "VIDEO").contains(output))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.63"));
            String master = resourceLoader.readAuthorizedResource(
                    skill.getSkillCode(), version.getId(), "SKILL.md", userId, false);
            String systemPrompt = resourceLoader.readAuthorizedResource(
                    skill.getSkillCode(), version.getId(), "system_prompt.md", userId, false);
            StringBuilder instruction = new StringBuilder(master).append("\n\n").append(systemPrompt);
            for (SkillPackageResourceLoader.SelectedResource resource :
                    resourceLoader.select(skill.getSkillCode(), version, "", "")) {
                if (instruction.length() + resource.content().length() > 100000)
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.generic_runtime_service.64"));
                instruction
                        .append("\n\n参考资源 ")
                        .append(resource.resourceKey())
                        .append(":\n")
                        .append(resource.content());
            }
            return new Member(
                    "SKILL",
                    skill.getId(),
                    version.getId(),
                    version.getPackageDigest(),
                    instruction.toString(),
                    output,
                    false,
                    1,
                    1,
                    600,
                    128000,
                    List.of(defaultStep()),
                    Map.of(),
                    version);
        }
        if (!"AGENT".equals(type))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.13"));
        RightHandRuntimeAgent agent = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getAgentCode, code)
                        .eq(RightHandRuntimeAgent::getAgentFamily, LEGACY_AGENT_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (agent == null
                || !NORMAL.equals(agent.getStatus())
                || !("PUBLIC".equals(agent.getVisibility()) || Objects.equals(agent.getOwnerUserId(), userId)))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.1"));
        RightHandRuntimeAgentVersion version = agentVersions.selectById(agent.getCurrentVersionId());
        if (version == null
                || !NORMAL.equals(version.getStatus())
                || !NORMAL.equals(version.getDelFlag())
                || !Objects.equals(version.getAgentId(), agent.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.65"));
        requireLegacyAgentVersion(agent, version);
        LegacyRuntimeAgentRequests.DraftPayload definition;
        try {
            definition = JSON.parseObject(version.getDefinitionJson(), LegacyRuntimeAgentRequests.DraftPayload.class);
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.66"));
        }
        Map<String, Long> childVersions = new LinkedHashMap<>();
        List<RightHandRuntimeAgentSkillRef> pinned =
                skillRefs.selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, version.getId()));
        if (pinned.size() != new LinkedHashSet<>(definition.getAllowedSkillCodes()).size())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.67"));
        Set<Long> pinnedVersionIds = new LinkedHashSet<>();
        for (RightHandRuntimeAgentSkillRef ref : pinned) pinnedVersionIds.add(ref.getSkillVersionId());
        Map<Long, RightHandSkillVersion> pinnedVersions = resourceLoader.loadVersions(pinnedVersionIds);
        for (RightHandRuntimeAgentSkillRef ref : pinned) {
            RightHandSkill child = skills.selectById(ref.getSkillId());
            RightHandSkillVersion childVersion = pinnedVersions.get(ref.getSkillVersionId());
            if (child == null
                    || !NORMAL.equals(child.getStatus())
                    || !NORMAL.equals(child.getDelFlag())
                    || !Objects.equals(child.getSkillCode(), ref.getSkillCode())
                    || childVersion == null
                    || !NORMAL.equals(childVersion.getStatus())
                    || !NORMAL.equals(childVersion.getDelFlag())
                    || !Objects.equals(childVersion.getSkillId(), child.getId())
                    || !Objects.equals(childVersion.getPackageDigest(), ref.getPackageDigest())
                    || !("PUBLIC".equals(child.getVisibility()) || Objects.equals(child.getOwnerUserId(), userId)))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.generic_runtime_service.12"));
            childVersions.put(ref.getSkillCode(), ref.getSkillVersionId());
        }
        List<LegacyRuntimeAgentRequests.Step> configured = definition.getSteps();
        return new Member(
                "AGENT",
                agent.getId(),
                version.getId(),
                version.getPackageDigest(),
                version.getInstruction(),
                definition.getOutputKind(),
                Boolean.TRUE.equals(definition.getClarificationEnabled()),
                definition.getMaxSteps(),
                definition.getMaxTaskCount(),
                definition.getMaxDurationSeconds(),
                definition.getMaxEstimatedTokens(),
                configured.isEmpty() ? List.of(defaultStep()) : configured,
                childVersions,
                version);
    }

    private String chooseModel(Member member, String requested) {
        if ("SKILL".equals(member.type()))
            return modelService
                    .resolve((RightHandSkillVersion) member.version(), requested)
                    .modelCode();
        LegacyRuntimeAgentRequests.DraftPayload definition =
                legacyDefinition((RightHandRuntimeAgentVersion) member.version());
        String chosen = StrUtil.isBlank(requested) ? definition.getDefaultModelCode() : requested;
        if (!definition.getSelectableModelCodes().contains(chosen)
                || !modelService
                        .activeModels(List.of(chosen), definition.getOutputKind())
                        .containsKey(chosen))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.4"));
        return chosen;
    }

    private static LegacyRuntimeAgentRequests.Step defaultStep() {
        LegacyRuntimeAgentRequests.Step step = new LegacyRuntimeAgentRequests.Step();
        step.setStepKey("generate");
        step.setKind("MODEL");
        return step;
    }

    private static String stepPrompt(JSONObject frozen, LegacyRuntimeAgentRequests.Step step, String prior) {
        JSONObject input = frozen.getJSONObject("request");
        String base = StrUtil.blankToDefault(input.getString("prompt"), "");
        StringBuilder text = new StringBuilder();
        if (StrUtil.isNotBlank(step.getInstruction()))
            text.append(step.getInstruction()).append("\n\n");
        text.append(base);
        if (StrUtil.isNotBlank(prior)) text.append("\n\n上一步输出：\n").append(prior);
        if (text.length() > 100000)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.68"));
        return text.toString();
    }

    private static String outputText(String outputJson) {
        if (StrUtil.isBlank(outputJson)) return null;
        try {
            JSONObject output = JSON.parseObject(outputJson);
            if (!"TEXT".equals(StrUtil.blankToDefault(output.getString("mediaType"), "TEXT"))) return null;
            return output.getString("textContent");
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static String resultMediaType(String outputJson) {
        if (StrUtil.isBlank(outputJson)) return "TEXT";
        try {
            return StrUtil.blankToDefault(JSON.parseObject(outputJson).getString("mediaType"), "TEXT");
        } catch (RuntimeException error) {
            return "INVALID";
        }
    }

    private static String taskStatus(String status) {
        if ("SUCCEEDED".equals(status)) return "SUCCEEDED";
        if ("FAILED".equals(status)) return "FAILED";
        if (isMediaCanceled(status)) return "CANCELED";
        return "RUNNING";
    }

    private static boolean isMediaCanceled(String status) {
        return "CANCELLED".equals(status) || "CANCELED".equals(status);
    }

    private static String limit(String value, int max) {
        return value == null ? null : value.substring(0, Math.min(value.length(), max));
    }

    private record Member(
            String type,
            Long id,
            Long versionId,
            String digest,
            String instruction,
            String outputKind,
            boolean clarificationEnabled,
            int maxSteps,
            int maxTaskCount,
            int maxDurationSeconds,
            int maxEstimatedTokens,
            List<LegacyRuntimeAgentRequests.Step> steps,
            Map<String, Long> childVersions,
            Object version) {}

    private record SubmissionEvidence(RightHandRuntimeRun run, RightHandRuntimeRunStep step, RightHandMediaTask task) {}

    private record CancelDecision(String blockedMessage) {
        private static CancelDecision completed() {
            return new CancelDecision(null);
        }

        private static CancelDecision blocked(String message) {
            return new CancelDecision(message);
        }
    }
}
