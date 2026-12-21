package cn.tolim.righthand.application.core.runtime.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.service.AssistantImageSkillInvocationResolver;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantAgentModelReadinessService;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantLoopExecutorRegistry;
import cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantBindingPolicy;
import cn.tolim.righthand.application.core.runtime.assistant.SpatialPrevisGuidancePolicy;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentDraft;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeModuleAgentBinding;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.dto.RuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.dto.RuntimeAgentViews;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentDraftMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentToolRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeModuleAgentBindingMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRelation;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRelationMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.service.PackageDocumentReferences;
import cn.tolim.righthand.application.core.skill.service.SkillModelConfiguration;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillPackageResourceLoader;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.groups.Default;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RuntimeAgentAdminService {
    private static final String NORMAL = "0";
    private static final String DELETED = "1";
    private static final String DISABLED = "1";
    private static final String EDITING = "EDITING";
    private static final String FROZEN = "FROZEN";
    private static final Set<String> LEGACY_COMMUNITY_PACKAGE_CODES = Set.of(
            "community-screenwriter-model-options-v1",
            "community-universal-model-options-v1",
            "community-universal-skill-authoring-v1");
    private static final String ACTIVE = "ACTIVE";
    private static final String ASSISTANT_FAMILY = RuntimeAgentRequests.ASSISTANT_LOOP;
    private static final String TEXT_CHAT = "text.chat";
    private static final String TEXT_OUTPUT_KIND = "TEXT";
    private static final String UNIVERSAL = "UNIVERSAL";
    private static final String SCREENWRITER = "SCREENWRITER";
    private static final String SPATIAL_PREVIS = "SPATIAL_PREVIS";
    private static final String UNIVERSAL_AGENT = "universal_canvas_agent";
    private static final String SCREENWRITER_AGENT = "story_script_agent";
    private static final String SPATIAL_PREVIS_AGENT = "spatial_previs_agent";
    private static final Map<String, BuiltinDefinition> BUILTINS = Map.of(
            UNIVERSAL_AGENT,
                    new BuiltinDefinition(UNIVERSAL_AGENT, UNIVERSAL, "agents/universal_canvas_agent/manifest.json"),
            SCREENWRITER_AGENT,
                    new BuiltinDefinition(SCREENWRITER_AGENT, SCREENWRITER, "agents/story_script_agent/manifest.json"),
            SPATIAL_PREVIS_AGENT,
                    new BuiltinDefinition(
                            SPATIAL_PREVIS_AGENT, SPATIAL_PREVIS, "agents/spatial_previs_agent/manifest.json"));
    private static final List<String> MODULE_CODES = List.of(UNIVERSAL, SCREENWRITER, SPATIAL_PREVIS);

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private cn.tolim.righthand.application.core.runtime.assistant.AssistantModuleExtensionRegistry moduleRegistry;

    private List<String> moduleCodes() {
        return moduleRegistry == null ? MODULE_CODES : moduleRegistry.moduleCodes();
    }

    private static final Set<String> TERMINAL_RUN_STATUSES =
            Set.of("SUCCEEDED", "FAILED", "STOPPED", "CANCELLED", "CANCELED");
    private static final Set<String> TERMINAL_STEP_STATUSES =
            Set.of("SUCCEEDED", "FAILED", "FAILED_PRETASK", "CANCELLED", "CANCELLED_PRETASK", "CANCELED");
    private final RightHandRuntimeAgentMapper agents;
    private final RightHandRuntimeAgentDraftMapper drafts;
    private final RightHandRuntimeAgentVersionMapper versions;
    private final RightHandRuntimeModuleAgentBindingMapper moduleBindingMapper;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper runSteps;
    private final RightHandRuntimeAgentSkillRefMapper skillRefs;
    private final RightHandRuntimeAgentToolRefMapper toolRefs;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper skillVersions;
    private final RightHandSkillRelationMapper skillRelations;
    private final SkillModelService modelService;
    private final SkillPackageResourceLoader packageResourceLoader;
    private final AssistantAgentModelReadinessService modelReadiness;
    private final SkillRuntimeEntrypointReadinessService skillReadiness;
    private final RuntimeToolRegistry tools;
    private final AssistantLoopExecutorRegistry loopExecutors;
    private final RuntimeAgentAdminAudit audit;
    private final RuntimeAgentVersionLoader versionLoader;
    private final Validator validator;

    public List<SkillAdminVO.TextModelOption> modelOptions() {
        return modelService.adminOptionsForOutputKind(TEXT_OUTPUT_KIND);
    }

    public List<RuntimeAgentViews.SkillOption> skillOptions() {
        List<RightHandSkill> identities = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .eq(RightHandSkill::getOwnerType, "PLATFORM")
                .eq(RightHandSkill::getVisibility, "PUBLIC")
                .eq(RightHandSkill::getStatus, NORMAL)
                .eq(RightHandSkill::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkill::getId));
        if (identities.isEmpty()) return List.of();
        Map<Long, RightHandSkill> identityMap = identities.stream()
                .collect(Collectors.toMap(
                        RightHandSkill::getId, Function.identity(), (left, right) -> left, LinkedHashMap::new));
        return skillVersions
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .in(RightHandSkillVersion::getSkillId, identityMap.keySet())
                        .eq(RightHandSkillVersion::getVisibility, "PUBLIC")
                        .eq(RightHandSkillVersion::getPublishStatus, "PUBLISHED")
                        .eq(RightHandSkillVersion::getStatus, NORMAL)
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillVersion::getSkillId)
                        .orderByDesc(RightHandSkillVersion::getId))
                .stream()
                .filter(version -> publicAgentSkillBindingReady(
                        identityMap.get(version.getSkillId()), version, version.getPackageDigest()))
                .map(version -> {
                    RightHandSkill skill = identityMap.get(version.getSkillId());
                    RuntimeAgentViews.SkillOption item = new RuntimeAgentViews.SkillOption();
                    item.setSkillId(skill.getId());
                    item.setSkillVersionId(version.getId());
                    item.setSkillCode(skill.getSkillCode());
                    item.setName(skill.getName());
                    item.setVersionCode(version.getVersionCode());
                    item.setPackageDigest(version.getPackageDigest());
                    item.setInvocationScope(version.getInvocationScope());
                    return item;
                })
                .toList();
    }

    public List<RuntimeToolRegistry.Descriptor> toolOptions() {
        return tools.options();
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.BuiltinImportView importBuiltin(
            RuntimeAgentRequests.BuiltinImport request, Long actorId, String actor) {
        BuiltinDefinition definition = BUILTINS.get(request.getAgentCode());
        if (definition == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.1"));
        String builtinPackageVersionCode = builtinPackageVersionCode(definition);
        boolean replaceExistingDraft = Boolean.TRUE.equals(request.getReplaceExistingDraft());
        if (!replaceExistingDraft
                && (request.getExpectedDraftId() != null || StrUtil.isNotBlank(request.getExpectedDraftDigest())))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.2"));
        if (replaceExistingDraft
                && (request.getExpectedDraftId() == null || StrUtil.isBlank(request.getExpectedDraftDigest())))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.3"), 409);
        RightHandRuntimeAgent existing = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getAgentCode, definition.agentCode())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing != null) {
            if (!ASSISTANT_FAMILY.equals(existing.getAgentFamily()))
                throw new ServiceException("AGENT_CODE_FAMILY_CONFLICT", 409);
            if (!NORMAL.equals(existing.getDelFlag())) throw new ServiceException("Agent code already exists", 409);
            if (replaceExistingDraft) {
                existing = requireAgentForUpdate(existing.getId());
                if (!Objects.equals(existing.getAgentCode(), definition.agentCode()))
                    throw new ServiceException(
                            Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.4"), 409);
            }
            RightHandRuntimeAgentDraft editing = drafts
                    .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                            .eq(RightHandRuntimeAgentDraft::getAgentId, existing.getId())
                            .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                            .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                            .last(replaceExistingDraft ? "FOR UPDATE" : "LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (editing != null) {
                if (!replaceExistingDraft)
                    return builtinImportView(existing, editing, "EXISTING_DRAFT", "已有编辑中草稿", builtinPackageVersionCode);
                return replaceBuiltinDraft(definition, existing, editing, request, actor, builtinPackageVersionCode);
            }
            if (replaceExistingDraft)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.5"), 409);
            BuiltinDraft builtin = builtinDraft(definition);
            RuntimeAgentRequests.DraftPayload body = builtin.payload();
            body.setAgentId(existing.getId());
            body.setBaseVersionId(existing.getCurrentVersionId());
            if (existing.getCurrentVersionId() != null) {
                RuntimeAgentRequests.DraftPayload current =
                        rawDefinition(requireOwnedVersion(existing.getId(), existing.getCurrentVersionId()));
                body.setModelCapabilityCode(current.getModelCapabilityCode());
                body.setDefaultModelCode(current.getDefaultModelCode());
                body.setSelectableModelCodes(new ArrayList<>(safe(current.getSelectableModelCodes())));
                body.setTemperatureBasisPoints(current.getTemperatureBasisPoints());
            }
            RuntimeAgentViews.ValidationView validation = validate(body);
            if (!validation.isValid())
                throw new ServiceException(validation.getErrors().get(0).message());
            String draftJson = canonicalDraft(body);
            RightHandRuntimeAgentDraft draft = new RightHandRuntimeAgentDraft();
            draft.setAgentId(existing.getId());
            draft.setOwnerUserId(actorId);
            draft.setActiveKey(activeKey(existing.getId(), actorId));
            draft.setBaseVersionId(existing.getCurrentVersionId());
            draft.setDraftJson(draftJson);
            draft.setDraftDigest(SecureUtil.sha256(draftJson));
            draft.setStatus(EDITING);
            draft.setCreateBy(actor);
            draft.setCreateTime(new Date());
            draft.setUpdateBy(actor);
            draft.setUpdateTime(new Date());
            drafts.insert(draft);
            audit.record("builtin/refresh", existing.getId(), existing.getCurrentVersionId(), actor);
            return builtinImportView(existing, draft, "REFRESHED_DRAFT", "已从正式内置包创建升级草稿", builtinPackageVersionCode);
        }
        if (replaceExistingDraft)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.4"), 409);

        BuiltinDraft builtin = builtinDraft(definition);
        RightHandRuntimeAgent agent = new RightHandRuntimeAgent();
        agent.setAgentCode(definition.agentCode());
        agent.setName(StrUtil.blankToDefault(builtin.name(), definition.agentCode()));
        agent.setDescription("内置主Agent草稿，发布与启用均需管理员显式操作");
        agent.setOwnerType("PLATFORM");
        agent.setVisibility("PRIVATE");
        agent.setAgentFamily(ASSISTANT_FAMILY);
        agent.setStatus(DISABLED);
        agent.setDelFlag(NORMAL);
        touch(agent, actor, true);
        try {
            agents.insert(agent);
        } catch (DuplicateKeyException conflict) {
            RightHandRuntimeAgent raced = agents
                    .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                            .eq(RightHandRuntimeAgent::getAgentCode, definition.agentCode())
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (raced != null) {
                if (!ASSISTANT_FAMILY.equals(raced.getAgentFamily()))
                    throw new ServiceException("AGENT_CODE_FAMILY_CONFLICT", 409);
                if (!NORMAL.equals(raced.getDelFlag())) throw new ServiceException("Agent code already exists", 409);
                return builtinImportView(raced, actorId, "EXISTS", "Agent已存在", builtinPackageVersionCode);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.6"));
        }

        RuntimeAgentRequests.DraftPayload body = builtin.payload();
        body.setAgentId(agent.getId());
        ConversationAgentDefaults.apply(body, supportsContextPreparation(body));
        RuntimeAgentViews.ValidationView validation = validate(body);
        if (!validation.isValid())
            throw new ServiceException(validation.getErrors().get(0).message());
        String draftJson = canonicalDraft(body);
        RightHandRuntimeAgentDraft draft = new RightHandRuntimeAgentDraft();
        draft.setAgentId(agent.getId());
        draft.setOwnerUserId(actorId);
        draft.setActiveKey(activeKey(agent.getId(), actorId));
        draft.setBaseVersionId(null);
        draft.setDraftJson(draftJson);
        draft.setDraftDigest(SecureUtil.sha256(draftJson));
        draft.setStatus(EDITING);
        draft.setCreateBy(actor);
        draft.setCreateTime(new Date());
        draft.setUpdateBy(actor);
        draft.setUpdateTime(new Date());
        drafts.insert(draft);
        audit.record("builtin/import", agent.getId(), null, actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return builtinImportView(agent, draft, "CREATED", "已导入草稿", builtinPackageVersionCode);
    }

    private RuntimeAgentViews.BuiltinImportView replaceBuiltinDraft(
            BuiltinDefinition definition,
            RightHandRuntimeAgent agent,
            RightHandRuntimeAgentDraft editing,
            RuntimeAgentRequests.BuiltinImport request,
            String actor,
            String builtinPackageVersionCode) {
        if (!Objects.equals(editing.getId(), request.getExpectedDraftId())
                || !Objects.equals(editing.getDraftDigest(), request.getExpectedDraftDigest()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.5"), 409);

        RuntimeAgentRequests.DraftPayload previous = parseDraft(editing.getDraftJson());
        RuntimeAgentRequests.DraftPayload body = builtinDraft(definition).payload();
        body.setAgentId(agent.getId());
        body.setBaseVersionId(agent.getCurrentVersionId());
        body.setModelCapabilityCode(previous.getModelCapabilityCode());
        body.setDefaultModelCode(previous.getDefaultModelCode());
        body.setSelectableModelCodes(new ArrayList<>(safe(previous.getSelectableModelCodes())));
        body.setTemperatureBasisPoints(previous.getTemperatureBasisPoints());
        RuntimeAgentViews.ValidationView validation = validate(body);
        if (!validation.isValid())
            throw new ServiceException(validation.getErrors().get(0).message());

        String draftJson = canonicalDraft(body);
        String draftDigest = SecureUtil.sha256(draftJson);
        Date updateTime = new Date();
        int changed = drafts.update(
                null,
                Wrappers.<RightHandRuntimeAgentDraft>lambdaUpdate()
                        .eq(RightHandRuntimeAgentDraft::getId, editing.getId())
                        .eq(RightHandRuntimeAgentDraft::getAgentId, agent.getId())
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, editing.getOwnerUserId())
                        .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                        .eq(RightHandRuntimeAgentDraft::getDraftDigest, request.getExpectedDraftDigest())
                        .set(RightHandRuntimeAgentDraft::getBaseVersionId, agent.getCurrentVersionId())
                        .set(RightHandRuntimeAgentDraft::getDraftJson, draftJson)
                        .set(RightHandRuntimeAgentDraft::getDraftDigest, draftDigest)
                        .set(RightHandRuntimeAgentDraft::getUpdateBy, actor)
                        .set(RightHandRuntimeAgentDraft::getUpdateTime, updateTime));
        if (changed != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.5"), 409);

        editing.setBaseVersionId(agent.getCurrentVersionId());
        editing.setDraftJson(draftJson);
        editing.setDraftDigest(draftDigest);
        editing.setUpdateBy(actor);
        editing.setUpdateTime(updateTime);
        audit.record("builtin/replace-draft", agent.getId(), agent.getCurrentVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return builtinImportView(agent, editing, "UPDATED_DRAFT", "已用当前正式内置包更新本人草稿", builtinPackageVersionCode);
    }

    public List<RuntimeAgentViews.ModuleBindingView> moduleBindings() {
        Map<String, RightHandRuntimeModuleAgentBinding> rows = moduleBindingMapper
                .selectList(Wrappers.<RightHandRuntimeModuleAgentBinding>lambdaQuery()
                        .in(RightHandRuntimeModuleAgentBinding::getModuleCode, moduleCodes())
                        .eq(RightHandRuntimeModuleAgentBinding::getStatus, ACTIVE)
                        .eq(RightHandRuntimeModuleAgentBinding::getDelFlag, NORMAL))
                .stream()
                .collect(Collectors.toMap(
                        RightHandRuntimeModuleAgentBinding::getModuleCode, Function.identity(), (left, right) -> left));
        List<RuntimeAgentViews.ModuleBindingView> result = new ArrayList<>();
        for (String moduleCode : moduleCodes()) result.add(moduleBindingView(moduleCode, rows.get(moduleCode)));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.ModuleBindingView activateModuleBinding(
            RuntimeAgentRequests.ModuleBindingActivate request, String actor) {
        String expectedAgentCode = expectedAgentCode(request.getModuleCode());
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getAgentId());
        if (!NORMAL.equals(agent.getStatus()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.7"));
        if (!expectedAgentCode.equals(agent.getAgentCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.8"));
        RightHandRuntimeAgentVersion version = requireOwnedVersion(agent.getId(), request.getVersionId());
        requireNativeActiveVersion(version);
        if (!Objects.equals(agent.getCurrentVersionId(), version.getId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.9"));
        if (!NORMAL.equals(version.getStatus()) || !FROZEN.equals(version.getPublishStatus()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.10"));
        Availability runtime = availability(version);
        if (!runtime.available())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.11"));

        RightHandRuntimeModuleAgentBinding other = moduleBindingMapper
                .selectList(Wrappers.<RightHandRuntimeModuleAgentBinding>lambdaQuery()
                        .eq(RightHandRuntimeModuleAgentBinding::getRuntimeAgentId, agent.getId())
                        .ne(RightHandRuntimeModuleAgentBinding::getModuleCode, request.getModuleCode())
                        .eq(RightHandRuntimeModuleAgentBinding::getStatus, ACTIVE)
                        .eq(RightHandRuntimeModuleAgentBinding::getDelFlag, NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (other != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.12"));

        RightHandRuntimeModuleAgentBinding binding = moduleBindingMapper
                .selectList(Wrappers.<RightHandRuntimeModuleAgentBinding>lambdaQuery()
                        .eq(RightHandRuntimeModuleAgentBinding::getModuleCode, request.getModuleCode())
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        boolean active = binding != null && ACTIVE.equals(binding.getStatus()) && NORMAL.equals(binding.getDelFlag());
        long currentRevision = active && binding.getBindingRevision() != null ? binding.getBindingRevision() : 0L;
        if (currentRevision != request.getExpectedBindingRevision())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.13"));
        Date now = new Date();
        if (binding == null) {
            binding = new RightHandRuntimeModuleAgentBinding();
            binding.setModuleCode(request.getModuleCode());
            binding.setCreateBy(actor);
            binding.setCreateTime(now);
        }
        binding.setRuntimeAgentId(agent.getId());
        binding.setActiveVersionId(version.getId());
        binding.setBindingRevision(currentRevision + 1L);
        binding.setStatus(ACTIVE);
        binding.setDelFlag(NORMAL);
        binding.setUpdateBy(actor);
        binding.setUpdateTime(now);
        try {
            if (binding.getId() == null) moduleBindingMapper.insert(binding);
            else moduleBindingMapper.updateById(binding);
        } catch (DuplicateKeyException conflict) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.13"));
        }
        audit.record("module-binding/activate", agent.getId(), version.getId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return moduleBindingView(request.getModuleCode(), binding);
    }

    public Page<RuntimeAgentViews.AgentSummary> page(RuntimeAgentRequests.Page request) {
        RuntimeAgentRequests.Page source = request == null ? new RuntimeAgentRequests.Page() : request;
        Page<RightHandRuntimeAgent> page = agents.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getAgentFamily, ASSISTANT_FAMILY)
                        .eq(!Boolean.TRUE.equals(source.getIncludeDeleted()), RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .eq(
                                StrUtil.isNotBlank(source.getStatus()),
                                RightHandRuntimeAgent::getStatus,
                                source.getStatus())
                        .and(
                                StrUtil.isNotBlank(source.getKeyword()),
                                q -> q.like(RightHandRuntimeAgent::getAgentCode, source.getKeyword())
                                        .or()
                                        .like(RightHandRuntimeAgent::getName, source.getKeyword()))
                        .orderByDesc(RightHandRuntimeAgent::getId));
        Page<RuntimeAgentViews.AgentSummary> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        Map<Long, RightHandRuntimeAgentVersion> currentVersions = versionMap(page.getRecords().stream()
                .map(RightHandRuntimeAgent::getCurrentVersionId)
                .filter(Objects::nonNull)
                .toList());
        ListValidationContext context = listValidationContext(page.getRecords(), currentVersions);
        result.setRecords(page.getRecords().stream()
                .map(agent -> summary(
                        agent,
                        agent.getCurrentVersionId() == null ? null : currentVersions.get(agent.getCurrentVersionId()),
                        context))
                .toList());
        return result;
    }

    public RuntimeAgentViews.AgentSummary detail(Long id) {
        RightHandRuntimeAgent agent = requireAgent(id);
        RightHandRuntimeAgentVersion version =
                agent.getCurrentVersionId() == null ? null : versions.selectById(agent.getCurrentVersionId());
        return summary(agent, version);
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.AgentSummary create(RuntimeAgentRequests.Create request, String actor) {
        requireAvailableCode(request.getAgentCode());
        RightHandRuntimeAgent agent = new RightHandRuntimeAgent();
        agent.setAgentCode(StrUtil.trim(request.getAgentCode()));
        agent.setName(StrUtil.trim(request.getName()));
        agent.setDescription(StrUtil.trim(request.getDescription()));
        agent.setIconUrl(StrUtil.trim(request.getIconUrl()));
        agent.setOwnerType("PLATFORM");
        agent.setVisibility(request.getVisibility());
        agent.setAgentFamily(ASSISTANT_FAMILY);
        agent.setStatus(DISABLED);
        agent.setDelFlag(NORMAL);
        touch(agent, actor, true);
        try {
            agents.insert(agent);
        } catch (DuplicateKeyException error) {
            requireAvailableCode(request.getAgentCode());
            throw new ServiceException("Agent code already exists", 409);
        }
        audit.record("create", agent.getId(), null, actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return summary(agent, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void editIdentity(RuntimeAgentRequests.Identity request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getId());
        agent.setName(StrUtil.trim(request.getName()));
        agent.setDescription(StrUtil.trim(request.getDescription()));
        agent.setIconUrl(StrUtil.trim(request.getIconUrl()));
        if (request.getVisibility() != null) agent.setVisibility(request.getVisibility());
        touch(agent, actor, false);
        agents.updateById(agent);
        audit.record("identity/edit", agent.getId(), agent.getCurrentVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.StatusView status(RuntimeAgentRequests.Status request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getId());
        if (NORMAL.equals(request.getStatus())) {
            if (agent.getCurrentVersionId() == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.14"));
            RightHandRuntimeAgentVersion version = requireVersion(agent.getCurrentVersionId());
            requireNativeActiveVersion(version);
            Availability availability = availability(version);
            if (!availability.available())
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.11"));
        }
        agent.setStatus(request.getStatus());
        touch(agent, actor, false);
        agents.updateById(agent);
        audit.record("status", agent.getId(), agent.getCurrentVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        RuntimeAgentViews.StatusView receipt = new RuntimeAgentViews.StatusView();
        receipt.setId(agent.getId());
        receipt.setStatus(agent.getStatus());
        receipt.setUpdateTime(agent.getUpdateTime());
        return receipt;
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.IdentityStateView remove(Long id, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(id);
        ensureRemovable(agent);
        Date now = new Date();
        int changed = agents.update(
                null,
                Wrappers.<RightHandRuntimeAgent>lambdaUpdate()
                        .eq(RightHandRuntimeAgent::getId, agent.getId())
                        .eq(RightHandRuntimeAgent::getAgentFamily, ASSISTANT_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .set(RightHandRuntimeAgent::getStatus, DISABLED)
                        .set(RightHandRuntimeAgent::getDelFlag, DELETED)
                        .set(RightHandRuntimeAgent::getUpdateBy, actor)
                        .set(RightHandRuntimeAgent::getUpdateTime, now));
        ensureIdentityChanged(changed);
        audit.record("identity/delete", agent.getId(), agent.getCurrentVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return identityState(agent.getId(), DISABLED, DELETED, now);
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.IdentityStateView restore(Long id, String actor) {
        RightHandRuntimeAgent agent = requireAgentIdentityForUpdate(id);
        if (!DELETED.equals(agent.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.15"), 409);
        Date now = new Date();
        int changed = agents.update(
                null,
                Wrappers.<RightHandRuntimeAgent>lambdaUpdate()
                        .eq(RightHandRuntimeAgent::getId, agent.getId())
                        .eq(RightHandRuntimeAgent::getAgentFamily, ASSISTANT_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, DELETED)
                        .set(RightHandRuntimeAgent::getStatus, DISABLED)
                        .set(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .set(RightHandRuntimeAgent::getUpdateBy, actor)
                        .set(RightHandRuntimeAgent::getUpdateTime, now));
        ensureIdentityChanged(changed);
        audit.record("identity/restore", agent.getId(), agent.getCurrentVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return identityState(agent.getId(), DISABLED, NORMAL, now);
    }

    public RuntimeAgentViews.DraftView draft(Long agentId, Long baseVersionId, Long actorId, String actor) {
        RightHandRuntimeAgent agent = requireAgent(agentId);
        RightHandRuntimeAgentDraft editing = drafts
                .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                        .eq(RightHandRuntimeAgentDraft::getAgentId, agentId)
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                        .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (editing != null) {
            RuntimeAgentRequests.DraftPayload body = parseDraft(editing.getDraftJson());
            RuntimeAgentViews.DraftView view = draftView(agent, body, editing);
            audit.record("draft/detail", agentId, editing.getBaseVersionId(), actor);
            return view;
        }
        Long sourceId = baseVersionId != null ? baseVersionId : agent.getCurrentVersionId();
        RuntimeAgentRequests.DraftPayload body =
                sourceId == null ? emptyDraft(agentId) : rawDefinition(requireOwnedVersion(agentId, sourceId));
        if (sourceId != null) {
            body.setPackageVersionCode(null);
        }
        body.setAgentId(agentId);
        body.setBaseVersionId(sourceId);
        ConversationAgentDefaults.apply(body, supportsContextPreparation(body));
        RuntimeAgentViews.DraftView view = draftView(agent, body, null);
        audit.record("draft/detail", agentId, sourceId, actor);
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.DraftView saveDraft(RuntimeAgentRequests.DraftSave request, Long actorId, String actor) {
        ConversationAgentDefaults.apply(request, supportsContextPreparation(request));
        requireDraftShape(request);
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getAgentId());
        requireDraftReferences(request);
        RightHandRuntimeAgentDraft draft = request.getDraftId() == null
                ? null
                : drafts
                        .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                                .eq(RightHandRuntimeAgentDraft::getId, request.getDraftId())
                                .eq(RightHandRuntimeAgentDraft::getAgentId, request.getAgentId())
                                .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                                .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                                .last("FOR UPDATE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (request.getDraftId() != null && draft == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.16"));
        if (draft != null && !Objects.equals(draft.getDraftDigest(), request.getDraftDigest()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.17"));
        preserveNativeBindingSelector(request, draft);
        String body = canonicalDraft(request);
        String digest = SecureUtil.sha256(body);
        if (draft == null) {
            drafts.update(
                    null,
                    Wrappers.<RightHandRuntimeAgentDraft>lambdaUpdate()
                            .eq(RightHandRuntimeAgentDraft::getActiveKey, activeKey(request.getAgentId(), actorId))
                            .eq(RightHandRuntimeAgentDraft::getStatus, "PUBLISHED")
                            .set(RightHandRuntimeAgentDraft::getActiveKey, null));
            RightHandRuntimeAgentDraft existing = drafts
                    .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                            .eq(RightHandRuntimeAgentDraft::getActiveKey, activeKey(request.getAgentId(), actorId))
                            .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (existing != null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.18"));
            draft = new RightHandRuntimeAgentDraft();
            draft.setAgentId(request.getAgentId());
            draft.setOwnerUserId(actorId);
            draft.setActiveKey(activeKey(request.getAgentId(), actorId));
            draft.setStatus(EDITING);
            draft.setCreateBy(actor);
            draft.setCreateTime(new Date());
        }
        draft.setBaseVersionId(request.getBaseVersionId());
        draft.setDraftJson(body);
        draft.setDraftDigest(digest);
        draft.setUpdateBy(actor);
        draft.setUpdateTime(new Date());
        if (draft.getId() == null) drafts.insert(draft);
        else drafts.updateById(draft);
        audit.record("draft/save", agent.getId(), request.getBaseVersionId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
        return draftView(agent, parseDraft(body), draft);
    }

    public RuntimeAgentViews.ValidationView validate(RuntimeAgentRequests.DraftPayload request) {
        return validateNewVersion(request, null);
    }

    public RuntimeAgentViews.ValidationView validateForActor(RuntimeAgentRequests.DraftPayload request, Long actorId) {
        requireAgent(request == null ? null : request.getAgentId());
        if (actorId == null || actorId <= 0)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.19"));
        RightHandRuntimeAgentDraft editing = drafts
                .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                        .eq(RightHandRuntimeAgentDraft::getAgentId, request.getAgentId())
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                        .eq(RightHandRuntimeAgentDraft::getActiveKey, activeKey(request.getAgentId(), actorId))
                        .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        preserveNativeBindingSelector(request, editing);
        return validateNewVersion(request, null);
    }

    private void preserveNativeBindingSelector(
            RuntimeAgentRequests.DraftPayload request, RightHandRuntimeAgentDraft editing) {
        RuntimeAgentRequests.ResponsePolicy submitted = request.getResponsePolicy();
        if (submitted != null && submitted.getNativeToolBindingsSchemaVersion() != null) {
            String explicit = submitted.getNativeToolBindingsSchemaVersion();
            if (!NativeAssistantBindingPolicy.supportedSelector(explicit))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.20"));
            return;
        }
        RuntimeAgentRequests.DraftPayload trusted = editing == null ? null : parseDraft(editing.getDraftJson());
        if (editing == null) {
            RightHandRuntimeAgentVersion base = baseVersion(request);
            if (base != null) trusted = rawDefinition(base);
        }
        String selector = trusted == null || trusted.getResponsePolicy() == null
                ? null
                : trusted.getResponsePolicy().getNativeToolBindingsSchemaVersion();
        if (submitted == null) {
            if (selector != null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.21"));
            return;
        }
        submitted.setNativeToolBindingsSchemaVersion(selector);
    }

    private RuntimeAgentViews.ValidationView validateNewVersion(
            RuntimeAgentRequests.DraftPayload request,
            AssistantAgentModelReadinessService.Verification preverifiedModel) {
        return validate(request, preverifiedModel, false);
    }

    private RuntimeAgentViews.ValidationView validateStoredVersion(
            RuntimeAgentRequests.DraftPayload request,
            AssistantAgentModelReadinessService.Verification preverifiedModel) {
        return validate(request, preverifiedModel, true);
    }

    private RuntimeAgentViews.ValidationView validate(
            RuntimeAgentRequests.DraftPayload request,
            AssistantAgentModelReadinessService.Verification preverifiedModel,
            boolean storedVersion) {
        return validate(request, preverifiedModel, storedVersion, null, null);
    }

    private RuntimeAgentViews.ValidationView validate(
            RuntimeAgentRequests.DraftPayload request,
            AssistantAgentModelReadinessService.Verification preverifiedModel,
            boolean storedVersion,
            ListValidationContext context,
            RightHandRuntimeAgent preloadedAgent) {
        RightHandRuntimeAgent agent =
                preloadedAgent == null ? requireAgent(request == null ? null : request.getAgentId()) : preloadedAgent;
        RuntimeAgentViews.ValidationView result = new RuntimeAgentViews.ValidationView();
        List<RuntimeAgentViews.Issue> errors = result.getErrors();
        validator.validate(request, Default.class, RuntimeAgentRequests.PublishReady.class).stream()
                .sorted(Comparator.comparing(
                        violation -> violation.getPropertyPath().toString()))
                .forEach(violation ->
                        errors.add(issue(violation.getPropertyPath().toString(), violation.getMessage())));
        if (!RuntimeAgentRequests.ASSISTANT_LOOP.equals(request.getExecutorType()))
            errors.add(issue(
                    "executorType",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.56")));
        validateProtocol(request.getProtocolVersion(), storedVersion, errors);
        if (!TEXT_CHAT.equals(request.getModelCapabilityCode()))
            errors.add(issue(
                    "modelCapabilityCode",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.57")));
        List<String> selectableModelCodes = safe(request.getSelectableModelCodes());
        if (request.getSelectableModelCodes() == null)
            errors.add(issue(
                    "selectableModelCodes",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.58")));
        else if (selectableModelCodes.isEmpty() || selectableModelCodes.size() > 20)
            errors.add(issue(
                    "selectableModelCodes",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.59")));
        for (int index = 0; index < selectableModelCodes.size(); index++) {
            String modelCode = selectableModelCodes.get(index);
            if (StrUtil.isBlank(modelCode)
                    || modelCode.length() > 100
                    || !Objects.equals(modelCode, StrUtil.trim(modelCode)))
                errors.add(issue(
                        "selectableModelCodes[" + index + "]",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.60")));
        }
        Set<String> modelCodes =
                selectableModelCodes.stream().filter(StrUtil::isNotBlank).collect(Collectors.toSet());
        if (modelCodes.size()
                != selectableModelCodes.stream().filter(StrUtil::isNotBlank).count())
            errors.add(issue(
                    "selectableModelCodes",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.61")));
        if (!modelCodes.contains(request.getDefaultModelCode()))
            errors.add(issue(
                    "defaultModelCode",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.62")));
        validateResponsePolicy(request, errors);
        RuntimeAgentRequests.ResponsePolicy responsePolicy = request.getResponsePolicy();
        AssistantAgentModelReadinessService.Verification modelVerification = preverifiedModel == null
                ? modelReadiness.verify(
                        request.getModelCapabilityCode(),
                        request.getDefaultModelCode(),
                        request.getSelectableModelCodes(),
                        responsePolicy == null ? null : responsePolicy.getMode(),
                        responsePolicy == null ? null : responsePolicy.getMaxRepairAttempts())
                : preverifiedModel;
        addModelVerificationIssue(errors, modelVerification);
        validateSchemas(request, errors);
        validateFormalPackage(request, errors);
        validateSkills(request, errors, context);
        validateTools(request, errors, storedVersion ? agent : null);
        if (SpatialPrevisGuidancePolicy.appliesToAgent(agent.getAgentCode())
                && !SpatialPrevisGuidancePolicy.validDraftBindings(request))
            errors.add(issue(
                    "toolBindings",
                    Messages.get("error.application_core.runtime.assistant.spatial_previs_guidance_policy.1")));
        result.setValid(errors.isEmpty());
        if (errors.isEmpty()) result.setDraftDigest(SecureUtil.sha256(canonicalDraft(request)));
        if (!loopExecutors.isAvailable(request.getProtocolVersion()))
            result.getWarnings()
                    .add(issue(
                            "runtimeAvailability",
                            Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.63")));
        return result;
    }

    private void requireDraftShape(RuntimeAgentRequests.DraftPayload request) {
        validator.validate(request, Default.class).stream()
                .sorted(Comparator.comparing(
                        violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .ifPresent(message -> {
                    throw new ServiceException(message);
                });
        if (StrUtil.isNotBlank(request.getInputSchemaJson()) && !jsonObject(request.getInputSchemaJson()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.22"));
        if (StrUtil.isNotBlank(request.getOutputSchemaJson()) && !jsonObject(request.getOutputSchemaJson()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.23"));
    }

    private void requireDraftReferences(RuntimeAgentRequests.DraftPayload request) {
        List<RuntimeAgentViews.Issue> errors = new ArrayList<>();
        validatePackageResources(request, errors);
        validateSkills(request, errors);
        validateTools(request, errors, null);
        if (!errors.isEmpty()) throw new ServiceException(errors.get(0).message());
    }

    @Transactional(rollbackFor = Exception.class)
    public RuntimeAgentViews.VersionView publish(RuntimeAgentRequests.Publish request, Long actorId, String actor) {
        RightHandRuntimeAgentDraft draft = drafts
                .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                        .eq(RightHandRuntimeAgentDraft::getId, request.getDraftId())
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                        .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (draft == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.16"));
        if (!Objects.equals(draft.getDraftDigest(), request.getDraftDigest()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.17"));
        RuntimeAgentRequests.DraftPayload body = parseDraft(draft.getDraftJson());
        ConversationAgentDefaults.requireForPublication(body, supportsContextPreparation(body));
        if (StrUtil.isNotBlank(body.getPackageVersionCode())
                && !Objects.equals(body.getPackageVersionCode(), request.getVersionCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.24"));
        RuntimeAgentRequests.ResponsePolicy policy = body.getResponsePolicy();
        AssistantAgentModelReadinessService.Verification modelVerification = modelReadiness.verify(
                body.getModelCapabilityCode(),
                body.getDefaultModelCode(),
                body.getSelectableModelCodes(),
                policy == null ? null : policy.getMode(),
                policy == null ? null : policy.getMaxRepairAttempts());
        RuntimeAgentViews.ValidationView validation = validateNewVersion(body, modelVerification);
        if (!validation.isValid())
            throw new ServiceException(validation.getErrors().get(0).message());
        requireAgent(draft.getAgentId());
        RightHandRuntimeAgentVersion version = toVersion(body, request.getVersionCode(), actor, modelVerification);
        try {
            versions.insert(version);
        } catch (DuplicateKeyException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.25"));
        }
        for (RuntimeAgentRequests.SkillBinding binding : safe(body.getSkillBindings())) {
            RightHandRuntimeAgentSkillRef ref = new RightHandRuntimeAgentSkillRef();
            ref.setAgentVersionId(version.getId());
            ref.setSkillId(binding.getSkillId());
            ref.setSkillVersionId(binding.getSkillVersionId());
            ref.setSkillCode(binding.getSkillCode());
            ref.setPackageDigest(binding.getPackageDigest());
            skillRefs.insert(ref);
        }
        for (RuntimeAgentRequests.ToolBinding binding : safe(body.getToolBindings())) {
            RightHandRuntimeAgentToolRef ref = new RightHandRuntimeAgentToolRef();
            ref.setAgentVersionId(version.getId());
            ref.setToolCode(binding.getToolCode());
            ref.setContractVersion(binding.getContractVersion());
            ref.setSchemaDigest(binding.getSchemaDigest());
            toolRefs.insert(ref);
        }
        drafts.update(
                null,
                Wrappers.<RightHandRuntimeAgentDraft>lambdaUpdate()
                        .eq(RightHandRuntimeAgentDraft::getId, draft.getId())
                        .set(RightHandRuntimeAgentDraft::getStatus, "PUBLISHED")
                        .set(RightHandRuntimeAgentDraft::getActiveKey, null)
                        .set(RightHandRuntimeAgentDraft::getUpdateBy, actor)
                        .set(RightHandRuntimeAgentDraft::getUpdateTime, new Date()));
        audit.record("draft/publish", body.getAgentId(), version.getId(), actor);
        versionLoader.refreshAfterCommit(body.getAgentId());
        return versionView(version, requireAgent(body.getAgentId()).getCurrentVersionId());
    }

    public Page<RuntimeAgentViews.VersionView> versions(RuntimeAgentRequests.VersionPage request) {
        RightHandRuntimeAgent agent = requireAgent(request.getAgentId());
        Page<RightHandRuntimeAgentVersion> page = versions.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                        .eq(RightHandRuntimeAgentVersion::getAgentId, request.getAgentId())
                        .eq(RightHandRuntimeAgentVersion::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeAgentVersion::getId));
        Page<RuntimeAgentViews.VersionView> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(version -> versionSummary(version, agent.getCurrentVersionId()))
                .toList());
        return result;
    }

    public RuntimeAgentViews.VersionView version(Long id, String actor) {
        RightHandRuntimeAgentVersion version = requireVersion(id);
        RightHandRuntimeAgent agent = requireAgent(version.getAgentId());
        RuntimeAgentViews.VersionView view = versionView(version, agent.getCurrentVersionId());
        audit.record("version/detail", agent.getId(), version.getId(), actor);
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public void activate(RuntimeAgentRequests.Activate request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getAgentId());
        RightHandRuntimeAgentVersion version = requireOwnedVersion(agent.getId(), request.getVersionId());
        requireNativeActiveVersion(version);
        if (!Objects.equals(agent.getCurrentVersionId(), request.getExpectedCurrentVersionId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.26"));
        if (!NORMAL.equals(version.getStatus()) || !FROZEN.equals(version.getPublishStatus()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.27"));
        Availability availability = availability(version);
        if (!availability.available())
            throw new ServiceException("Agent runtime unavailable: " + availability.reason(), 409);
        agent.setCurrentVersionId(version.getId());
        touch(agent, actor, false);
        agents.updateById(agent);
        audit.record("version/activate", agent.getId(), version.getId(), actor);
        versionLoader.refreshAfterCommit(agent.getId());
    }

    private void validateSchemas(RuntimeAgentRequests.DraftPayload request, List<RuntimeAgentViews.Issue> errors) {
        if (!jsonObject(request.getInputSchemaJson()))
            errors.add(issue(
                    "inputSchemaJson",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.22")));
        if (!jsonObject(request.getOutputSchemaJson()))
            errors.add(issue(
                    "outputSchemaJson",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.23")));
        for (String field : List.of("inputSchemaJson", "outputSchemaJson")) {
            try {
                cn.tolim.righthand.application.core.skill.service.SkillContractExamples.validate(
                        field,
                        field.equals("inputSchemaJson") ? request.getInputSchemaJson() : request.getOutputSchemaJson());
            } catch (RuntimeException invalid) {
                errors.add(issue(field, invalid.getMessage()));
            }
        }
    }

    private void validateFormalPackage(
            RuntimeAgentRequests.DraftPayload request, List<RuntimeAgentViews.Issue> errors) {
        if (StrUtil.isBlank(request.getMainMarkdown()))
            errors.add(issue(
                    "mainMarkdown",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.64")));
        if (StrUtil.isBlank(request.getSystemPrompt()))
            errors.add(issue(
                    "systemPrompt",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.65")));
        if (!Objects.equals(request.getInstruction(), request.getSystemPrompt()))
            errors.add(issue(
                    "instruction",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.66")));
        if (RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1.equals(request.getProtocolVersion())
                && !Objects.equals(request.getMainMarkdown(), request.getSystemPrompt()))
            errors.add(issue(
                    "mainMarkdown",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.67")));
        validatePackageResources(request, errors);
        List<RuntimeAgentRequests.PackageResource> resources = safe(request.getResources());
        Map<String, String> documents = new LinkedHashMap<>();
        Map<String, String> fields = new LinkedHashMap<>();
        documents.put("SP.md", request.getSystemPrompt());
        fields.put("SP.md", "systemPrompt");
        for (int index = 0; index < resources.size(); index++) {
            RuntimeAgentRequests.PackageResource resource = resources.get(index);
            if (resource != null && safeAgentReferencePath(resource.getFilePath())) {
                documents.put(resource.getFilePath(), resource.getContent());
                fields.put(resource.getFilePath(), "resources[" + index + "].content");
            }
        }
        for (PackageDocumentReferences.MissingReference reference : PackageDocumentReferences.validate(documents)) {
            errors.add(issue(
                    fields.get(reference.sourcePath()),
                    Messages.get(
                            "error.application_core.runtime.service.runtime_agent_admin_service.68",
                            reference.line(),
                            reference.targetPath())));
        }
    }

    private void validatePackageResources(
            RuntimeAgentRequests.DraftPayload request, List<RuntimeAgentViews.Issue> errors) {
        Set<String> keys = new HashSet<>();
        Set<String> paths = new HashSet<>();
        List<RuntimeAgentRequests.PackageResource> resources = safe(request.getResources());
        for (int index = 0; index < resources.size(); index++) {
            RuntimeAgentRequests.PackageResource resource = resources.get(index);
            String field = "resources[" + index + "]";
            if (resource == null) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.69")));
                continue;
            }
            if (StrUtil.isBlank(resource.getResourceKey())
                    || !resource.getResourceKey().matches("[a-z0-9][a-z0-9._-]{0,99}")
                    || !keys.add(resource.getResourceKey()))
                errors.add(issue(
                        field + ".resourceKey",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.70")));
            if (!safeAgentReferencePath(resource.getFilePath()) || !paths.add(resource.getFilePath()))
                errors.add(issue(
                        field + ".filePath",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.71")));
            if (StrUtil.isBlank(resource.getContent()))
                errors.add(issue(
                        field + ".content",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.72")));
            try {
                if (JSON.parseObject(StrUtil.blankToDefault(resource.getRouteJson(), "{}")) == null)
                    throw new IllegalArgumentException();
            } catch (RuntimeException invalid) {
                errors.add(issue(
                        field + ".routeJson",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.73")));
            }
        }
    }

    private void validateResponsePolicy(
            RuntimeAgentRequests.DraftPayload request, List<RuntimeAgentViews.Issue> errors) {
        RuntimeAgentRequests.ResponsePolicy policy = request.getResponsePolicy();
        if (policy == null) {
            errors.add(issue(
                    "responsePolicy",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.74")));
            return;
        }
        Integer repairs = policy.getMaxRepairAttempts();
        if (repairs == null || repairs < 0 || repairs > 2) {
            errors.add(issue(
                    "responsePolicy.maxRepairAttempts",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.75")));
            return;
        }
        if (repairs > 0)
            errors.add(issue(
                    "responsePolicy.maxRepairAttempts",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.76")));
        boolean nativeProtocol = RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1.equals(request.getProtocolVersion());
        String nativeSelector = policy.getNativeToolBindingsSchemaVersion();
        if (nativeSelector != null
                && (!nativeProtocol || !NativeAssistantBindingPolicy.supportedSelector(nativeSelector)))
            errors.add(issue(
                    "responsePolicy.nativeToolBindingsSchemaVersion",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.77")));
        if (nativeProtocol) {
            if (RuntimeAgentRequests.NATIVE_TOOL_STREAM.equals(policy.getMode()) && repairs == 0) return;
            errors.add(issue(
                    "responsePolicy.mode",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.78")));
            return;
        }
        if (RuntimeAgentRequests.STRICT_LOCAL_JSON.equals(policy.getMode())
                || RuntimeAgentRequests.NATIVE_JSON_SCHEMA.equals(policy.getMode())) return;
        errors.add(issue(
                "responsePolicy.mode",
                Messages.get("error.application_core.runtime.assistant.assistant_agent_model_readiness_service.4")));
    }

    private void addModelVerificationIssue(
            List<RuntimeAgentViews.Issue> errors, AssistantAgentModelReadinessService.Verification verification) {
        if (verification.ready()) return;
        String field = switch (verification.failure()) {
            case MODEL_CAPABILITY -> "modelCapabilityCode";
            case RESPONSE_POLICY, NATIVE_UNAVAILABLE, NATIVE_TOOL_UNAVAILABLE -> "responsePolicy.mode";
            case MODEL_CONFIG, MODEL_UNAVAILABLE -> "selectableModelCodes";
            default -> null;
        };
        if (field != null
                && errors.stream().noneMatch(existing -> existing.field().startsWith(field)))
            errors.add(issue(field, verification.reason()));
    }

    private void validateSkills(RuntimeAgentRequests.DraftPayload request, List<RuntimeAgentViews.Issue> errors) {
        validateSkills(request, errors, null);
    }

    private void validateSkills(
            RuntimeAgentRequests.DraftPayload request,
            List<RuntimeAgentViews.Issue> errors,
            ListValidationContext context) {
        if (request.getSkillBindings() == null) {
            errors.add(issue(
                    "skillBindings",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.79")));
            return;
        }
        if (request.getSkillBindings().size() > RuntimeAgentRequests.MAX_SKILL_BINDINGS) {
            errors.add(issue(
                    "skillBindings",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.80")));
            return;
        }
        List<RuntimeAgentRequests.SkillBinding> bindings = request.getSkillBindings();
        List<Long> skillIds = bindings.stream()
                .filter(Objects::nonNull)
                .map(RuntimeAgentRequests.SkillBinding::getSkillId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        List<Long> versionIds = bindings.stream()
                .filter(Objects::nonNull)
                .map(RuntimeAgentRequests.SkillBinding::getSkillVersionId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        Map<Long, RightHandSkill> skillById = context != null
                ? context.skills()
                : skillIds.isEmpty()
                        ? Map.of()
                        : skills.selectBatchIds(skillIds).stream()
                                .collect(Collectors.toMap(
                                        RightHandSkill::getId, Function.identity(), (left, right) -> left));
        Map<Long, RightHandSkillVersion> versionById = context != null
                ? context.skillVersions()
                : versionIds.isEmpty()
                        ? Map.of()
                        : skillVersions.selectBatchIds(versionIds).stream()
                                .collect(Collectors.toMap(
                                        RightHandSkillVersion::getId, Function.identity(), (left, right) -> left));
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < bindings.size(); i++) {
            RuntimeAgentRequests.SkillBinding binding = bindings.get(i);
            String field = "skillBindings[" + i + "]";
            if (binding == null) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.81")));
                continue;
            }
            if (binding.getSkillId() == null || binding.getSkillId() <= 0) {
                errors.add(issue(
                        field + ".skillId",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.82")));
                continue;
            }
            if (binding.getSkillVersionId() == null || binding.getSkillVersionId() <= 0) {
                errors.add(issue(
                        field + ".skillVersionId",
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.8")));
                continue;
            }
            if (StrUtil.isBlank(binding.getSkillCode())
                    || binding.getSkillCode().length() > 64) {
                errors.add(issue(
                        field + ".skillCode",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.83")));
                continue;
            }
            if (StrUtil.isBlank(binding.getPackageDigest())
                    || !binding.getPackageDigest().matches("[0-9a-f]{64}")) {
                errors.add(issue(
                        field + ".packageDigest",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.84")));
                continue;
            }
            if (!ids.add(binding.getSkillId())) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.85")));
                continue;
            }
            RightHandSkill skill = skillById.get(binding.getSkillId());
            RightHandSkillVersion version = versionById.get(binding.getSkillVersionId());
            if (skill == null || version == null || !Objects.equals(version.getSkillId(), skill.getId())) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.86")));
                continue;
            }
            if (!Objects.equals(binding.getSkillCode(), skill.getSkillCode())
                    || !Objects.equals(binding.getPackageDigest(), version.getPackageDigest())) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.87")));
                continue;
            }
            if (!(context == null
                    ? publicAgentSkillBindingReady(skill, version, binding.getPackageDigest())
                    : context.readySkills()
                            .contains(new SkillCoordinate(
                                    binding.getSkillId(), binding.getSkillVersionId(), binding.getPackageDigest()))))
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.88")));
        }
    }

    private boolean publicAgentSkillBindingReady(
            RightHandSkill skill, RightHandSkillVersion version, String expectedPackageDigest) {
        if (version != null && "IMAGE".equals(SkillModelService.outputKind(version)))
            return publicAgentImageBindingReady(skill, version, expectedPackageDigest);
        return publicAgentMethodBindingReady(skill, version, expectedPackageDigest);
    }

    private boolean publicAgentMethodBindingReady(
            RightHandSkill skill, RightHandSkillVersion version, String expectedPackageDigest) {
        if (skill == null
                || version == null
                || !NORMAL.equals(skill.getStatus())
                || !NORMAL.equals(skill.getDelFlag())
                || !Objects.equals(version.getSkillId(), skill.getId())
                || !Objects.equals(expectedPackageDigest, version.getPackageDigest())
                || !"TEXT".equals(SkillModelService.outputKind(version))
                || !skillReadiness.isPublicPlatformPackageVersionReady(skill, version)) return false;
        try {
            SkillRuntimeEntrypointReadinessService.ReadyEntrypoint ready =
                    skillReadiness.requireReadyMethod(skill, version.getId(), expectedPackageDigest);
            return ready != null
                    && ready.rootVersion() != null
                    && Objects.equals(version.getId(), ready.rootVersion().getId())
                    && Objects.equals(expectedPackageDigest, ready.rootVersion().getPackageDigest());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private boolean publicAgentImageBindingReady(
            RightHandSkill skill, RightHandSkillVersion version, String expectedPackageDigest) {
        if (skill == null
                || version == null
                || !NORMAL.equals(skill.getStatus())
                || !NORMAL.equals(skill.getDelFlag())
                || !Objects.equals(version.getSkillId(), skill.getId())
                || !Objects.equals(expectedPackageDigest, version.getPackageDigest())
                || !"PLATFORM".equals(skill.getOwnerType())
                || !"PUBLIC".equals(skill.getVisibility())
                || !"ENTRYPOINT".equals(skill.getInvocationScope())
                || !"PROMPT".equals(skill.getExecutorType())
                || !"PUBLIC".equals(version.getVisibility())
                || !"ENTRYPOINT".equals(version.getInvocationScope())
                || !"PROMPT".equals(version.getExecutorType())
                || !"PUBLISHED".equals(version.getPublishStatus())
                || !"IMAGE".equals(SkillModelService.outputKind(version))
                || !AssistantImageSkillInvocationResolver.hasStrictSchemas(version)
                || !skillReadiness.isPublicPlatformPackageVersionReady(skill, version)) return false;
        try {
            JSONObject definition = JSON.parseObject(version.getDefinitionJson());
            return definition != null
                    && cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsDefinition(
                            version.getDefinitionJson());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private void validateTools(
            RuntimeAgentRequests.DraftPayload request,
            List<RuntimeAgentViews.Issue> errors,
            RightHandRuntimeAgent storedAgent) {
        if (request.getToolBindings() == null) {
            errors.add(issue(
                    "toolBindings",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.89")));
            return;
        }
        List<RuntimeAgentRequests.ToolBinding> bindings = request.getToolBindings();
        if (bindings.size() > RuntimeAgentRequests.MAX_TOOL_BINDINGS) {
            errors.add(issue(
                    "toolBindings",
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.90")));
            return;
        }
        String moduleCode = storedAgent == null || moduleRegistry == null
                ? null
                : moduleRegistry.moduleCodes().stream()
                        .filter(code -> Objects.equals(storedAgent.getAgentCode(), moduleRegistry.agentCode(code)))
                        .findFirst()
                        .orElse(null);
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < bindings.size(); i++) {
            RuntimeAgentRequests.ToolBinding binding = bindings.get(i);
            String field = "toolBindings[" + i + "]";
            if (binding == null) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.91")));
                continue;
            }
            if (StrUtil.isBlank(binding.getToolCode()) || binding.getToolCode().length() > 100) {
                errors.add(issue(
                        field + ".toolCode",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.92")));
                continue;
            }
            if (StrUtil.isBlank(binding.getContractVersion())
                    || binding.getContractVersion().length() > 32) {
                errors.add(issue(
                        field + ".contractVersion",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.93")));
                continue;
            }
            if (StrUtil.isBlank(binding.getSchemaDigest())
                    || !binding.getSchemaDigest().matches("[0-9a-f]{64}")) {
                errors.add(issue(
                        field + ".schemaDigest",
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.94")));
                continue;
            }
            if (!codes.add(binding.getToolCode())) {
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.95")));
                continue;
            }
            if (!tools.supports(binding.getToolCode())) {
                if (moduleCode == null || !moduleRegistry.isOptionalDiscoveryTool(moduleCode, binding.getToolCode()))
                    errors.add(issue(
                            field,
                            Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.96")));
                continue;
            }
            RuntimeToolRegistry.Descriptor descriptor = tools.require(binding.getToolCode());
            if (!Objects.equals(binding.getContractVersion(), descriptor.contractVersion())
                    || !Objects.equals(binding.getSchemaDigest(), descriptor.schemaDigest()))
                errors.add(issue(
                        field, Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.97")));
        }
    }

    private Availability availability(RightHandRuntimeAgentVersion version) {
        return availability(version, null);
    }

    private Availability availability(RightHandRuntimeAgentVersion version, ListValidationContext context) {
        AssistantAgentModelReadinessService.Verification modelVerification = context == null
                ? modelReadiness.verifyFrozen(version.getModelConfigJson(), version.getDefinitionJson())
                : context.modelVerifications().get(version.getId());
        if (modelVerification == null) return new Availability(false, "版本定义不可读取");
        if (!modelVerification.ready()) return new Availability(false, modelVerification.reason());
        RuntimeAgentRequests.DraftPayload body;
        try {
            body = context == null
                    ? rawDefinition(version)
                    : context.definitions().get(version.getId());
        } catch (RuntimeException error) {
            return new Availability(false, "版本定义不可读取");
        }
        if (body == null) return new Availability(false, "版本定义不可读取");
        if (!RuntimeAgentRequests.ASSISTANT_LOOP.equals(body.getExecutorType())
                || !Set.of(RuntimeAgentRequests.ASSISTANT_LOOP_V1, RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1)
                        .contains(body.getProtocolVersion()))
            return new Availability(false, "版本不是受支持的Assistant Loop协议");
        if (!loopExecutors.isAvailable(body.getProtocolVersion()))
            return new Availability(false, "公共Assistant Loop执行器尚未唯一注册");
        if (!skillReferencesMatch(version.getId(), body.getSkillBindings(), context))
            return new Availability(false, "固定Skill版本引用不完整或摘要不一致");
        if (!toolReferencesMatch(version.getId(), body.getToolBindings(), context))
            return new Availability(false, "Tool允许范围引用不完整或契约摘要不一致");
        RuntimeAgentViews.ValidationView validation = context == null
                ? validateStoredVersion(body, modelVerification)
                : validate(
                        body, modelVerification, true, context, context.agents().get(body.getAgentId()));
        if (!validation.isValid())
            return new Availability(false, validation.getErrors().get(0).message());
        return new Availability(true, null);
    }

    static void validateProtocol(
            String protocolVersion, boolean allowLegacyProtocol, List<RuntimeAgentViews.Issue> errors) {
        if (RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1.equals(protocolVersion)) return;
        if (allowLegacyProtocol && RuntimeAgentRequests.ASSISTANT_LOOP_V1.equals(protocolVersion)) return;
        errors.add(issue(
                "protocolVersion",
                allowLegacyProtocol
                        ? "已冻结版本协议必须为assistant-loop/v1或assistant-loop/native-v1"
                        : "新Agent版本只允许assistant-loop/native-v1；assistant-loop/v1仅保留既有冻结运行恢复"));
    }

    private void requireNativeActiveVersion(RightHandRuntimeAgentVersion version) {
        RuntimeAgentRequests.DraftPayload body = rawDefinition(version);
        if (!supportsNewActivation(body.getProtocolVersion()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.28"));
    }

    static boolean supportsNewActivation(String protocolVersion) {
        return RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1.equals(protocolVersion);
    }

    private Availability activeAvailability(RightHandRuntimeAgentVersion version) {
        try {
            requireNativeActiveVersion(version);
        } catch (RuntimeException rejected) {
            return new Availability(false, rejected.getMessage());
        }
        return availability(version);
    }

    private boolean skillReferencesMatch(Long versionId, List<RuntimeAgentRequests.SkillBinding> bindings) {
        return skillReferencesMatch(versionId, bindings, null);
    }

    private boolean skillReferencesMatch(
            Long versionId, List<RuntimeAgentRequests.SkillBinding> bindings, ListValidationContext context) {
        if (bindings == null || bindings.stream().anyMatch(Objects::isNull)) return false;
        List<RightHandRuntimeAgentSkillRef> refs = context == null
                ? skillRefs.selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, versionId))
                : context.skillRefs().getOrDefault(versionId, List.of());
        if (refs.size() != safe(bindings).size()) return false;
        Map<Long, RuntimeAgentRequests.SkillBinding> expected = safe(bindings).stream()
                .collect(Collectors.toMap(
                        RuntimeAgentRequests.SkillBinding::getSkillId, Function.identity(), (left, right) -> left));
        return refs.stream().allMatch(ref -> {
            RuntimeAgentRequests.SkillBinding binding = expected.get(ref.getSkillId());
            return binding != null
                    && Objects.equals(binding.getSkillVersionId(), ref.getSkillVersionId())
                    && Objects.equals(binding.getSkillCode(), ref.getSkillCode())
                    && Objects.equals(binding.getPackageDigest(), ref.getPackageDigest());
        });
    }

    private boolean toolReferencesMatch(Long versionId, List<RuntimeAgentRequests.ToolBinding> bindings) {
        return toolReferencesMatch(versionId, bindings, null);
    }

    private boolean toolReferencesMatch(
            Long versionId, List<RuntimeAgentRequests.ToolBinding> bindings, ListValidationContext context) {
        if (bindings == null || bindings.stream().anyMatch(Objects::isNull)) return false;
        List<RightHandRuntimeAgentToolRef> refs = context == null
                ? toolRefs.selectList(Wrappers.<RightHandRuntimeAgentToolRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentToolRef::getAgentVersionId, versionId))
                : context.toolRefs().getOrDefault(versionId, List.of());
        if (refs.size() != safe(bindings).size()) return false;
        Map<String, RuntimeAgentRequests.ToolBinding> expected = safe(bindings).stream()
                .collect(Collectors.toMap(
                        RuntimeAgentRequests.ToolBinding::getToolCode, Function.identity(), (left, right) -> left));
        return refs.stream().allMatch(ref -> {
            RuntimeAgentRequests.ToolBinding binding = expected.get(ref.getToolCode());
            return binding != null
                    && Objects.equals(binding.getContractVersion(), ref.getContractVersion())
                    && Objects.equals(binding.getSchemaDigest(), ref.getSchemaDigest());
        });
    }

    private RuntimeAgentViews.AgentSummary summary(RightHandRuntimeAgent agent, RightHandRuntimeAgentVersion version) {
        return summary(agent, version, null);
    }

    private RuntimeAgentViews.AgentSummary summary(
            RightHandRuntimeAgent agent, RightHandRuntimeAgentVersion version, ListValidationContext context) {
        RuntimeAgentViews.AgentSummary view = new RuntimeAgentViews.AgentSummary();
        view.setId(agent.getId());
        view.setAgentCode(agent.getAgentCode());
        view.setName(agent.getName());
        view.setDescription(agent.getDescription());
        view.setIconUrl(agent.getIconUrl());
        view.setVisibility(agent.getVisibility());
        view.setAgentFamily(agent.getAgentFamily());
        view.setCurrentVersionId(agent.getCurrentVersionId());
        view.setStatus(agent.getStatus());
        view.setDelFlag(agent.getDelFlag());
        view.setUpdateTime(agent.getUpdateTime());
        Availability availability =
                version == null ? new Availability(false, "尚未激活版本") : availability(version, context);
        view.setRuntimeAvailability(availability.available() ? "AVAILABLE" : "UNAVAILABLE");
        view.setRuntimeUnavailableReason(availability.reason());
        return view;
    }

    private RuntimeAgentViews.VersionView versionView(RightHandRuntimeAgentVersion version, Long currentVersionId) {
        RuntimeAgentRequests.DraftPayload body = definitionForRead(version);
        RuntimeAgentViews.VersionView view = new RuntimeAgentViews.VersionView();
        copy(body, view);
        view.setId(version.getId());
        view.setVersionCode(version.getVersionCode());
        view.setPublishStatus(version.getPublishStatus());
        view.setPackageDigest(version.getPackageDigest());
        view.setStatus(version.getStatus());
        view.setCurrent(Objects.equals(version.getId(), currentVersionId));
        Availability availability = availability(version);
        view.setRuntimeAvailability(availability.available() ? "AVAILABLE" : "UNAVAILABLE");
        view.setRuntimeUnavailableReason(availability.reason());
        view.setCreateBy(version.getCreateBy());
        view.setCreateTime(version.getCreateTime());
        return view;
    }

    private RuntimeAgentViews.VersionView versionSummary(RightHandRuntimeAgentVersion version, Long currentVersionId) {
        RuntimeAgentViews.VersionView view = new RuntimeAgentViews.VersionView();
        RuntimeAgentRequests.DraftPayload body = definitionForRead(version);
        view.setAgentId(version.getAgentId());
        view.setExecutorType(body.getExecutorType());
        view.setProtocolVersion(body.getProtocolVersion());
        view.setModelCapabilityCode(body.getModelCapabilityCode());
        view.setDefaultModelCode(body.getDefaultModelCode());
        view.setId(version.getId());
        view.setVersionCode(version.getVersionCode());
        view.setPublishStatus(version.getPublishStatus());
        view.setPackageDigest(version.getPackageDigest());
        view.setStatus(version.getStatus());
        view.setCurrent(Objects.equals(version.getId(), currentVersionId));
        Availability availability = availability(version);
        view.setRuntimeAvailability(availability.available() ? "AVAILABLE" : "UNAVAILABLE");
        view.setRuntimeUnavailableReason(availability.reason());
        view.setCreateBy(version.getCreateBy());
        view.setCreateTime(version.getCreateTime());
        return view;
    }

    private RuntimeAgentRequests.DraftPayload definitionForRead(RightHandRuntimeAgentVersion version) {
        RuntimeAgentRequests.DraftPayload body = rawDefinition(version);
        normalizeLegacyStoredPackage(body);
        return body;
    }

    private RuntimeAgentRequests.DraftPayload rawDefinition(RightHandRuntimeAgentVersion version) {
        try {
            JSONObject rawDefinition = JSON.parseObject(version.getDefinitionJson());
            NativeAssistantBindingPolicy.explicitSelector(rawDefinition);
            RuntimeAgentRequests.DraftPayload body =
                    rawDefinition == null ? null : rawDefinition.toJavaObject(RuntimeAgentRequests.DraftPayload.class);
            if (body == null) throw new IllegalArgumentException();
            if (isLegacyCommunityPackage(version, body.getPackageVersionCode())) body.setPackageVersionCode(null);
            if (!rawDefinition.containsKey("protocolVersion"))
                body.setProtocolVersion(RuntimeAgentRequests.ASSISTANT_LOOP_V1);
            if (!rawDefinition.containsKey("checkpointPolicy")) body.setCheckpointPolicy("TURN_BOUNDARY");
            if (!rawDefinition.containsKey("responsePolicy")) body.setResponsePolicy(null);
            body.setAgentId(version.getAgentId());
            body.setInstruction(version.getInstruction());
            body.setInputSchemaJson(version.getInputSchemaJson());
            body.setOutputSchemaJson(version.getOutputSchemaJson());
            JSONObject model = JSON.parseObject(version.getModelConfigJson());
            body.setModelCapabilityCode(model.getString("modelCapabilityCode"));
            body.setDefaultModelCode(model.getString("defaultModelCode"));
            body.setSelectableModelCodes(model.getList("selectableModelCodes", String.class));
            body.setTemperatureBasisPoints(model.getInteger("temperatureBasisPoints"));
            return body;
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.29"));
        }
    }

    private RightHandRuntimeAgentVersion toVersion(
            RuntimeAgentRequests.DraftPayload body,
            String versionCode,
            String actor,
            AssistantAgentModelReadinessService.Verification modelVerification) {
        RightHandRuntimeAgentVersion version = new RightHandRuntimeAgentVersion();
        version.setAgentId(body.getAgentId());
        version.setVersionCode(versionCode);
        version.setPublishStatus(FROZEN);
        version.setInstruction(body.getSystemPrompt());
        version.setModelConfigJson(modelConfig(body, modelVerification));
        version.setInputSchemaJson(body.getInputSchemaJson());
        version.setOutputSchemaJson(body.getOutputSchemaJson());
        version.setDefinitionJson(definitionJson(body));
        version.setPackageDigest(RuntimeAgentVersionLoader.calculatePackageDigest(version));
        version.setStatus(NORMAL);
        version.setDelFlag(NORMAL);
        version.setCreateBy(actor);
        version.setCreateTime(new Date());
        version.setUpdateBy(actor);
        version.setUpdateTime(new Date());
        return version;
    }

    private String modelConfig(
            RuntimeAgentRequests.DraftPayload body, AssistantAgentModelReadinessService.Verification verification) {
        String mode = body.getResponsePolicy() == null
                ? null
                : body.getResponsePolicy().getMode();
        if (verification == null || !verification.ready() || !Objects.equals(mode, verification.responseMode()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.30"));
        return modelConfig(body);
    }

    private String modelConfig(RuntimeAgentRequests.DraftPayload body) {
        String mode = body.getResponsePolicy() == null
                ? null
                : body.getResponsePolicy().getMode();
        boolean nativeSchema = RuntimeAgentRequests.NATIVE_JSON_SCHEMA.equals(mode);
        boolean nativeTools = RuntimeAgentRequests.NATIVE_TOOL_STREAM.equals(mode);
        JSONObject model = baseJson(body, true);
        model.put("modelCapabilityCode", body.getModelCapabilityCode());
        model.put("defaultModelCode", body.getDefaultModelCode());
        model.put("selectableModelCodes", body.getSelectableModelCodes());
        model.put("candidateStrategy", "ADMIN_ORDERED_ALLOWLIST");
        model.put("temperatureBasisPoints", body.getTemperatureBasisPoints());
        model.put("nativeJsonSchemaSupported", nativeSchema);
        model.put("supportsStreaming", nativeTools);
        model.put("supportsToolCalling", nativeTools);
        model.put("nativeToolCallingSupported", nativeTools);
        return JSON.toJSONString(model);
    }

    private String definitionJson(RuntimeAgentRequests.DraftPayload body) {
        JSONObject definition = baseJson(body, false);
        definition.put("agentId", body.getAgentId());
        definition.put("baseVersionId", body.getBaseVersionId());
        definition.put("executorType", body.getExecutorType());
        definition.put("protocolVersion", body.getProtocolVersion());
        definition.put("mainMarkdown", body.getMainMarkdown());
        definition.put("systemPrompt", body.getSystemPrompt());
        definition.put("resources", mergePackageResources(definition.getJSONArray("resources"), body.getResources()));
        definition.put("checkpointPolicy", body.getCheckpointPolicy());
        definition.put("maxTurns", body.getMaxTurns());
        definition.put("maxToolCalls", body.getMaxToolCalls());
        definition.put("skillBindings", body.getSkillBindings());
        definition.put("toolBindings", body.getToolBindings());
        definition.put("packageVersionCode", body.getPackageVersionCode());
        JSONObject responsePolicy = definition.getJSONObject("responsePolicy");
        if (responsePolicy == null) responsePolicy = new JSONObject();
        if (body.getResponsePolicy() == null) responsePolicy = null;
        else {
            responsePolicy.put("mode", body.getResponsePolicy().getMode());
            responsePolicy.put("maxRepairAttempts", body.getResponsePolicy().getMaxRepairAttempts());
            String selector = body.getResponsePolicy().getNativeToolBindingsSchemaVersion();
            if (selector == null) responsePolicy.remove("nativeToolBindingsSchemaVersion");
            else responsePolicy.put("nativeToolBindingsSchemaVersion", selector);
        }
        definition.put("responsePolicy", responsePolicy);
        return JSON.toJSONString(definition);
    }

    private JSONObject baseJson(RuntimeAgentRequests.DraftPayload body, boolean model) {
        RightHandRuntimeAgentVersion base = baseVersion(body);
        String raw = base == null ? null : model ? base.getModelConfigJson() : base.getDefinitionJson();
        try {
            JSONObject value = StrUtil.isBlank(raw) ? new JSONObject() : JSON.parseObject(raw);
            return value == null ? new JSONObject() : value;
        } catch (RuntimeException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.31"));
        }
    }

    private RightHandRuntimeAgentVersion baseVersion(RuntimeAgentRequests.DraftPayload body) {
        if (body == null || body.getBaseVersionId() == null) return null;
        RightHandRuntimeAgentVersion base = versions.selectById(body.getBaseVersionId());
        if (base == null || !Objects.equals(base.getAgentId(), body.getAgentId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.32"));
        return base;
    }

    private List<JSONObject> mergePackageResources(
            JSONArray base, List<RuntimeAgentRequests.PackageResource> submitted) {
        Map<String, JSONObject> prior = new LinkedHashMap<>();
        if (base != null)
            for (Object raw : base) {
                JSONObject item = raw instanceof JSONObject object ? object : JSON.parseObject(JSON.toJSONString(raw));
                if (item != null && StrUtil.isNotBlank(item.getString("resourceKey")))
                    prior.put(item.getString("resourceKey"), item);
            }
        List<JSONObject> result = new ArrayList<>();
        for (RuntimeAgentRequests.PackageResource resource : safe(submitted)) {
            JSONObject item = prior.getOrDefault(resource.getResourceKey(), new JSONObject());
            item.put("resourceKey", resource.getResourceKey());
            item.put("filePath", resource.getFilePath());
            item.put("mimeType", resource.getMimeType());
            item.put("content", resource.getContent());
            item.put("routeJson", resource.getRouteJson());
            result.add(item);
        }
        return List.copyOf(result);
    }

    private String canonicalDraft(RuntimeAgentRequests.DraftPayload body) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("agentId", body.getAgentId());
        value.put("baseVersionId", body.getBaseVersionId());
        value.put("mainMarkdown", body.getMainMarkdown());
        value.put("systemPrompt", body.getSystemPrompt());
        value.put("resources", body.getResources());
        value.put("instruction", body.getInstruction());
        value.put("executorType", body.getExecutorType());
        value.put("protocolVersion", body.getProtocolVersion());
        value.put("modelCapabilityCode", body.getModelCapabilityCode());
        value.put("defaultModelCode", body.getDefaultModelCode());
        value.put("selectableModelCodes", body.getSelectableModelCodes());
        value.put("temperatureBasisPoints", body.getTemperatureBasisPoints());
        value.put("maxTurns", body.getMaxTurns());
        value.put("maxToolCalls", body.getMaxToolCalls());
        value.put("checkpointPolicy", body.getCheckpointPolicy());
        value.put("inputSchemaJson", body.getInputSchemaJson());
        value.put("outputSchemaJson", body.getOutputSchemaJson());
        value.put("responsePolicy", canonicalResponsePolicy(body.getResponsePolicy()));
        value.put("skillBindings", body.getSkillBindings());
        value.put("toolBindings", body.getToolBindings());
        value.put("packageVersionCode", body.getPackageVersionCode());
        value.put("preservedDefinitionJson", definitionJson(body));
        value.put("preservedModelConfigJson", modelConfig(body));
        return JSON.toJSONString(value, JSONWriter.Feature.WriteMapNullValue);
    }

    private RuntimeAgentRequests.DraftPayload parseDraft(String json) {
        try {
            JSONObject raw = JSON.parseObject(json);
            NativeAssistantBindingPolicy.explicitSelector(raw);
            RuntimeAgentRequests.DraftPayload body =
                    raw == null ? null : raw.toJavaObject(RuntimeAgentRequests.DraftPayload.class);
            if (body == null) throw new IllegalArgumentException();
            if (!raw.containsKey("protocolVersion")) body.setProtocolVersion(RuntimeAgentRequests.ASSISTANT_LOOP_V1);
            if (!raw.containsKey("checkpointPolicy")) body.setCheckpointPolicy("TURN_BOUNDARY");
            if (!raw.containsKey("responsePolicy")) body.setResponsePolicy(null);
            return body;
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.33"));
        }
    }

    private JSONObject canonicalResponsePolicy(RuntimeAgentRequests.ResponsePolicy policy) {
        if (policy == null) return null;
        JSONObject value = JSON.parseObject(JSON.toJSONString(policy, JSONWriter.Feature.WriteMapNullValue));
        if (policy.getNativeToolBindingsSchemaVersion() == null) value.remove("nativeToolBindingsSchemaVersion");
        return value;
    }

    private RuntimeAgentViews.DraftView draftView(
            RightHandRuntimeAgent agent, RuntimeAgentRequests.DraftPayload body, RightHandRuntimeAgentDraft draft) {
        RuntimeAgentViews.DraftView view = new RuntimeAgentViews.DraftView();
        copy(body, view);
        view.setAgentCode(agent.getAgentCode());
        view.setDraftId(draft == null ? null : draft.getId());
        view.setDraftDigest(draft == null ? SecureUtil.sha256(canonicalDraft(body)) : draft.getDraftDigest());
        view.setUpdateTime(draft == null ? null : draft.getUpdateTime());
        return view;
    }

    private RuntimeAgentRequests.DraftPayload emptyDraft(Long agentId) {
        RuntimeAgentRequests.DraftPayload body = new RuntimeAgentRequests.DraftPayload();
        body.setAgentId(agentId);
        body.setModelCapabilityCode(TEXT_CHAT);
        body.setMainMarkdown("# Agent\n");
        body.setSystemPrompt("");
        body.setInstruction("");
        return body;
    }

    private void copy(RuntimeAgentRequests.DraftPayload source, RuntimeAgentRequests.DraftPayload target) {
        target.setAgentId(source.getAgentId());
        target.setBaseVersionId(source.getBaseVersionId());
        target.setMainMarkdown(source.getMainMarkdown());
        target.setSystemPrompt(source.getSystemPrompt());
        target.setResources(source.getResources());
        target.setInstruction(source.getInstruction());
        target.setExecutorType(source.getExecutorType());
        target.setProtocolVersion(source.getProtocolVersion());
        target.setModelCapabilityCode(source.getModelCapabilityCode());
        target.setDefaultModelCode(source.getDefaultModelCode());
        target.setSelectableModelCodes(source.getSelectableModelCodes());
        target.setTemperatureBasisPoints(source.getTemperatureBasisPoints());
        target.setMaxTurns(source.getMaxTurns());
        target.setMaxToolCalls(source.getMaxToolCalls());
        target.setCheckpointPolicy(source.getCheckpointPolicy());
        target.setInputSchemaJson(source.getInputSchemaJson());
        target.setOutputSchemaJson(source.getOutputSchemaJson());
        target.setResponsePolicy(source.getResponsePolicy());
        target.setSkillBindings(source.getSkillBindings());
        target.setToolBindings(source.getToolBindings());
        target.setPackageVersionCode(source.getPackageVersionCode());
    }

    private RightHandRuntimeAgent requireAgent(Long id) {
        RightHandRuntimeAgent agent = id == null ? null : agents.selectById(id);
        if (agent == null || !NORMAL.equals(agent.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.34"));
        requireAssistantFamily(agent);
        return agent;
    }

    private RightHandRuntimeAgent requireAgentForUpdate(Long id) {
        RightHandRuntimeAgent agent = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getId, id)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (agent == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.34"));
        requireAssistantFamily(agent);
        return agent;
    }

    private RightHandRuntimeAgent requireAgentIdentityForUpdate(Long id) {
        RightHandRuntimeAgent agent = id == null
                ? null
                : agents
                        .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                                .eq(RightHandRuntimeAgent::getId, id)
                                .last("FOR UPDATE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (agent == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.34"));
        requireAssistantFamily(agent);
        return agent;
    }

    private void ensureRemovable(RightHandRuntimeAgent agent) {
        RightHandRuntimeModuleAgentBinding activeBinding = moduleBindingMapper
                .selectList(Wrappers.<RightHandRuntimeModuleAgentBinding>lambdaQuery()
                        .select(RightHandRuntimeModuleAgentBinding::getId)
                        .eq(RightHandRuntimeModuleAgentBinding::getRuntimeAgentId, agent.getId())
                        .eq(RightHandRuntimeModuleAgentBinding::getStatus, ACTIVE)
                        .eq(RightHandRuntimeModuleAgentBinding::getDelFlag, NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (activeBinding != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.35"), 409);

        List<Long> versionIds = versions
                .selectList(Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                        .select(RightHandRuntimeAgentVersion::getId)
                        .eq(RightHandRuntimeAgentVersion::getAgentId, agent.getId()))
                .stream()
                .map(RightHandRuntimeAgentVersion::getId)
                .filter(Objects::nonNull)
                .toList();
        if (versionIds.isEmpty()) return;

        RightHandRuntimeRun unclosed = runs
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(RightHandRuntimeRun::getId, RightHandRuntimeRun::getStatus)
                        .in(RightHandRuntimeRun::getVersionId, versionIds)
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .and(q -> q.isNull(RightHandRuntimeRun::getStatus)
                                .or()
                                .notIn(RightHandRuntimeRun::getStatus, TERMINAL_RUN_STATUSES))
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (unclosed != null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.36"), 409);

        List<Long> runIds = runs
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(RightHandRuntimeRun::getId)
                        .in(RightHandRuntimeRun::getVersionId, versionIds)
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL))
                .stream()
                .map(RightHandRuntimeRun::getId)
                .filter(Objects::nonNull)
                .toList();
        for (int start = 0; start < runIds.size(); start += 500) {
            List<Long> slice = runIds.subList(start, Math.min(start + 500, runIds.size()));
            RightHandRuntimeRunStep unsettled = runSteps
                    .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                            .select(
                                    RightHandRuntimeRunStep::getId,
                                    RightHandRuntimeRunStep::getStatus,
                                    RightHandRuntimeRunStep::getProviderAcceptanceState)
                            .in(RightHandRuntimeRunStep::getRunId, slice)
                            .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                            .and(q -> q.eq(RightHandRuntimeRunStep::getProviderAcceptanceState, "UNKNOWN")
                                    .or(accepted -> accepted.in(
                                                    RightHandRuntimeRunStep::getProviderAcceptanceState,
                                                    List.of("SUBMITTING", "ACCEPTED"))
                                            .and(state -> state.isNull(RightHandRuntimeRunStep::getStatus)
                                                    .or()
                                                    .notIn(
                                                            RightHandRuntimeRunStep::getStatus,
                                                            TERMINAL_STEP_STATUSES))))
                            .last("LIMIT 1 FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (unsettled != null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.37"), 409);
        }
    }

    private void ensureIdentityChanged(int changed) {
        if (changed != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.38"), 409);
    }

    private RuntimeAgentViews.IdentityStateView identityState(Long id, String status, String delFlag, Date updateTime) {
        RuntimeAgentViews.IdentityStateView view = new RuntimeAgentViews.IdentityStateView();
        view.setId(id);
        view.setStatus(status);
        view.setDelFlag(delFlag);
        view.setUpdateTime(updateTime);
        return view;
    }

    private RightHandRuntimeAgentVersion requireVersion(Long id) {
        RightHandRuntimeAgentVersion version = id == null ? null : versions.selectById(id);
        if (version == null || !NORMAL.equals(version.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.39"));
        requireAgent(version.getAgentId());
        return version;
    }

    private void requireAssistantFamily(RightHandRuntimeAgent agent) {
        if (agent == null || !ASSISTANT_FAMILY.equals(agent.getAgentFamily()))
            throw new ServiceException("AGENT_FAMILY_MISMATCH", 409);
    }

    private void requireAvailableCode(String agentCode) {
        RightHandRuntimeAgent existing = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .select(RightHandRuntimeAgent::getId, RightHandRuntimeAgent::getAgentFamily)
                        .eq(RightHandRuntimeAgent::getAgentCode, StrUtil.trim(agentCode))
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing == null) return;
        if (!ASSISTANT_FAMILY.equals(existing.getAgentFamily()))
            throw new ServiceException("AGENT_CODE_FAMILY_CONFLICT", 409);
        throw new ServiceException("Agent code already exists", 409);
    }

    private RightHandRuntimeAgentVersion requireOwnedVersion(Long agentId, Long versionId) {
        RightHandRuntimeAgentVersion version = requireVersion(versionId);
        if (!Objects.equals(agentId, version.getAgentId()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.40"));
        return version;
    }

    private Map<Long, RightHandRuntimeAgentVersion> versionMap(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return versions.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(
                        RightHandRuntimeAgentVersion::getId, Function.identity(), (left, right) -> left));
    }

    private ListValidationContext listValidationContext(
            List<RightHandRuntimeAgent> pageAgents, Map<Long, RightHandRuntimeAgentVersion> currentVersions) {
        Map<Long, RightHandRuntimeAgent> agentById = pageAgents.stream()
                .collect(Collectors.toMap(RightHandRuntimeAgent::getId, Function.identity(), (left, right) -> left));
        Map<Long, RuntimeAgentRequests.DraftPayload> definitions = new LinkedHashMap<>();
        Map<Long, AssistantAgentModelReadinessService.Verification> modelVerifications = new LinkedHashMap<>();
        for (RightHandRuntimeAgentVersion version : currentVersions.values()) {
            try {
                definitions.put(version.getId(), rawDefinition(version));
            } catch (RuntimeException ignored) {
            }
        }
        Set<String> agentModelCodes = definitions.values().stream()
                .flatMap(body -> safe(body.getSelectableModelCodes()).stream())
                .collect(Collectors.toSet());
        Map<String, cn.tolim.righthand.application.core.platform.domain.RightHandAiModel> activeAgentModels;
        try {
            activeAgentModels = modelService.activeModels(agentModelCodes, TEXT_OUTPUT_KIND);
        } catch (RuntimeException unavailable) {
            activeAgentModels = Map.of();
        }
        for (RightHandRuntimeAgentVersion version : currentVersions.values()) {
            if (!definitions.containsKey(version.getId())) continue;
            try {
                modelVerifications.put(
                        version.getId(),
                        modelReadiness.verifyFrozen(
                                version.getModelConfigJson(), version.getDefinitionJson(), activeAgentModels));
            } catch (RuntimeException ignored) {
            }
        }
        Set<Long> agentVersionIds = currentVersions.keySet();
        Map<Long, List<RightHandRuntimeAgentSkillRef>> refsByVersion = agentVersionIds.isEmpty()
                ? Map.of()
                : skillRefs
                        .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                                .in(RightHandRuntimeAgentSkillRef::getAgentVersionId, agentVersionIds))
                        .stream()
                        .collect(Collectors.groupingBy(RightHandRuntimeAgentSkillRef::getAgentVersionId));
        Map<Long, List<RightHandRuntimeAgentToolRef>> toolsByVersion = agentVersionIds.isEmpty()
                ? Map.of()
                : toolRefs
                        .selectList(Wrappers.<RightHandRuntimeAgentToolRef>lambdaQuery()
                                .in(RightHandRuntimeAgentToolRef::getAgentVersionId, agentVersionIds))
                        .stream()
                        .collect(Collectors.groupingBy(RightHandRuntimeAgentToolRef::getAgentVersionId));
        List<RuntimeAgentRequests.SkillBinding> allBindings = definitions.values().stream()
                .flatMap(body -> safe(body.getSkillBindings()).stream())
                .filter(Objects::nonNull)
                .toList();
        Set<Long> skillIds = allBindings.stream()
                .map(RuntimeAgentRequests.SkillBinding::getSkillId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> skillVersionIds = allBindings.stream()
                .map(RuntimeAgentRequests.SkillBinding::getSkillVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandSkill> skillById = skillIds.isEmpty()
                ? Map.of()
                : skills.selectBatchIds(skillIds).stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity(), (left, right) -> left));
        Map<Long, RightHandSkillVersion> skillVersionById = skillVersionIds.isEmpty()
                ? Map.of()
                : skillVersions.selectBatchIds(skillVersionIds).stream()
                        .collect(Collectors.toMap(
                                RightHandSkillVersion::getId, Function.identity(), (left, right) -> left));
        Set<SkillCoordinate> readySkills = readySkillCoordinates(allBindings, skillById, skillVersionById);
        return new ListValidationContext(
                Map.copyOf(agentById),
                Map.copyOf(definitions),
                Map.copyOf(modelVerifications),
                Map.copyOf(refsByVersion),
                Map.copyOf(toolsByVersion),
                Map.copyOf(skillById),
                Map.copyOf(skillVersionById),
                Set.copyOf(readySkills));
    }

    private Set<SkillCoordinate> readySkillCoordinates(
            List<RuntimeAgentRequests.SkillBinding> bindings,
            Map<Long, RightHandSkill> skillById,
            Map<Long, RightHandSkillVersion> versionById) {
        Map<Long, PackageCandidate> candidates = new LinkedHashMap<>();
        for (RuntimeAgentRequests.SkillBinding binding : bindings) {
            RightHandSkill skill = skillById.get(binding.getSkillId());
            RightHandSkillVersion version = versionById.get(binding.getSkillVersionId());
            if (skill != null
                    && version != null
                    && Objects.equals(version.getSkillId(), skill.getId())
                    && Objects.equals(binding.getSkillCode(), skill.getSkillCode())
                    && Objects.equals(binding.getPackageDigest(), version.getPackageDigest()))
                candidates.putIfAbsent(version.getId(), new PackageCandidate(skill, version));
        }
        if (candidates.isEmpty()) return Set.of();
        Set<Long> verifiedPackages = verifyPackageCandidates(new ArrayList<>(candidates.values()));
        Set<Long> candidateVersionIds = candidates.keySet();
        Set<Long> versionsWithRelations = candidateVersionIds.isEmpty()
                ? Set.of()
                : skillRelations
                        .selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                                .select(RightHandSkillRelation::getParentVersionId)
                                .in(RightHandSkillRelation::getParentVersionId, candidateVersionIds)
                                .eq(RightHandSkillRelation::getDelFlag, NORMAL))
                        .stream()
                        .map(RightHandSkillRelation::getParentVersionId)
                        .collect(Collectors.toSet());
        Set<String> modelCodes = candidates.values().stream()
                .flatMap(candidate -> SkillModelConfiguration.from(candidate.version()).selectableModelCodes().stream())
                .collect(Collectors.toSet());
        Map<String, cn.tolim.righthand.application.core.platform.domain.RightHandAiModel> activeModels =
                modelService.activeModels(modelCodes);
        Set<SkillCoordinate> ready = new HashSet<>();
        for (RuntimeAgentRequests.SkillBinding binding : bindings) {
            RightHandSkill skill = skillById.get(binding.getSkillId());
            RightHandSkillVersion version = versionById.get(binding.getSkillVersionId());
            if (!baseReadySkill(skill, version, binding.getPackageDigest(), verifiedPackages, activeModels)) continue;
            String outputKind = SkillModelService.outputKind(version);
            boolean image = "IMAGE".equals(outputKind);
            boolean contractReady;
            if (image) {
                contractReady = "ENTRYPOINT".equals(skill.getInvocationScope())
                        && "PROMPT".equals(skill.getExecutorType())
                        && "ENTRYPOINT".equals(version.getInvocationScope())
                        && "IMAGE".equals(outputKind)
                        && AssistantImageSkillInvocationResolver.hasStrictSchemas(version)
                        && imageCapabilityMatches(skill, version);
            } else {
                contractReady = "TEXT".equals(outputKind)
                        && Set.of("INTERNAL", "ENTRYPOINT").contains(version.getInvocationScope())
                        && !versionsWithRelations.contains(version.getId());
            }
            if (contractReady)
                ready.add(new SkillCoordinate(
                        binding.getSkillId(), binding.getSkillVersionId(), binding.getPackageDigest()));
        }
        return ready;
    }

    private boolean baseReadySkill(
            RightHandSkill skill,
            RightHandSkillVersion version,
            String expectedDigest,
            Set<Long> verifiedPackages,
            Map<String, cn.tolim.righthand.application.core.platform.domain.RightHandAiModel> activeModels) {
        if (skill == null
                || version == null
                || !NORMAL.equals(skill.getStatus())
                || !NORMAL.equals(skill.getDelFlag())
                || !"PLATFORM".equals(skill.getOwnerType())
                || !"PUBLIC".equals(skill.getVisibility())
                || !Objects.equals(version.getSkillId(), skill.getId())
                || !Objects.equals(expectedDigest, version.getPackageDigest())
                || !"PUBLIC".equals(version.getVisibility())
                || !"PUBLISHED".equals(version.getPublishStatus())
                || !"PROMPT".equals(version.getExecutorType())
                || !NORMAL.equals(version.getStatus())
                || !NORMAL.equals(version.getDelFlag())
                || !verifiedPackages.contains(version.getId())) return false;
        SkillModelConfiguration config = SkillModelConfiguration.from(version);
        String outputKind = SkillModelService.outputKind(version);
        return config.isValid()
                && config.selectableModelCodes().stream()
                        .map(activeModels::get)
                        .filter(Objects::nonNull)
                        .anyMatch(model -> SkillModelService.compatible(model, outputKind));
    }

    private boolean imageCapabilityMatches(RightHandSkill skill, RightHandSkillVersion version) {
        try {
            JSONObject definition = JSON.parseObject(version.getDefinitionJson());
            return definition != null
                    && cn.tolim.righthand.application.core.skill.service.SkillImageExecutionContract.supportsDefinition(
                            version.getDefinitionJson());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private Set<Long> verifyPackageCandidates(List<PackageCandidate> candidates) {
        if (candidates.isEmpty()) return Set.of();
        List<List<PackageCandidate>> batches = new ArrayList<>();
        for (PackageCandidate candidate : candidates) {
            List<PackageCandidate> target = batches.stream()
                    .filter(batch -> batch.stream()
                            .noneMatch(existing -> existing.skill()
                                    .getSkillCode()
                                    .equals(candidate.skill().getSkillCode())))
                    .findFirst()
                    .orElseGet(() -> {
                        List<PackageCandidate> batch = new ArrayList<>();
                        batches.add(batch);
                        return batch;
                    });
            target.add(candidate);
        }
        Set<Long> verified = new HashSet<>();
        batches.forEach(batch -> verifyPackageBatch(batch, verified));
        return verified;
    }

    private void verifyPackageBatch(List<PackageCandidate> candidates, Set<Long> verified) {
        if (candidates.isEmpty()) return;
        Map<String, RightHandSkillVersion> packages = candidates.stream()
                .collect(Collectors.toMap(
                        candidate -> candidate.skill().getSkillCode(), PackageCandidate::version,
                        (left, right) -> left, LinkedHashMap::new));
        try {
            packageResourceLoader.verifyVersions(packages);
            candidates.forEach(candidate -> verified.add(candidate.version().getId()));
        } catch (RuntimeException unavailable) {
            if (candidates.size() == 1) return;
            int middle = candidates.size() / 2;
            verifyPackageBatch(candidates.subList(0, middle), verified);
            verifyPackageBatch(candidates.subList(middle, candidates.size()), verified);
        }
    }

    private record SkillCoordinate(Long skillId, Long versionId, String packageDigest) {}

    private record PackageCandidate(RightHandSkill skill, RightHandSkillVersion version) {}

    private record ListValidationContext(
            Map<Long, RightHandRuntimeAgent> agents,
            Map<Long, RuntimeAgentRequests.DraftPayload> definitions,
            Map<Long, AssistantAgentModelReadinessService.Verification> modelVerifications,
            Map<Long, List<RightHandRuntimeAgentSkillRef>> skillRefs,
            Map<Long, List<RightHandRuntimeAgentToolRef>> toolRefs,
            Map<Long, RightHandSkill> skills,
            Map<Long, RightHandSkillVersion> skillVersions,
            Set<SkillCoordinate> readySkills) {}

    private boolean jsonObject(String value) {
        try {
            return JSON.parseObject(value) != null;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static RuntimeAgentViews.Issue issue(String field, String message) {
        return new RuntimeAgentViews.Issue(field, message);
    }

    private <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private void normalizeLegacyStoredPackage(RuntimeAgentRequests.DraftPayload body) {
        if (body == null) return;
        if (StrUtil.isBlank(body.getSystemPrompt()) && StrUtil.isNotBlank(body.getInstruction()))
            body.setSystemPrompt(body.getInstruction());
        if (StrUtil.isBlank(body.getInstruction()) && StrUtil.isNotBlank(body.getSystemPrompt()))
            body.setInstruction(body.getSystemPrompt());
        if (StrUtil.isBlank(body.getMainMarkdown())) body.setMainMarkdown("# Agent\n\n该历史版本发布时尚未保存独立主文件；请在下一版本补齐。\n");
        if (body.getResources() == null) body.setResources(new ArrayList<>());
    }

    private boolean safeAgentReferencePath(String path) {
        return path != null
                && path.matches("references/[a-z0-9][a-z0-9._/-]{0,180}")
                && !path.contains("..")
                && !path.contains("//");
    }

    private String builtinPackageVersionCode(BuiltinDefinition definition) {
        try {
            JSONObject manifest = JSON.parseObject(readResource(definition.manifestResource()));
            String version = manifest == null ? null : manifest.getString("version");
            if (manifest == null
                    || !definition.agentCode().equals(manifest.getString("code"))
                    || !validVersion(version))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.41"));
            return version;
        } catch (ServiceException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.42"));
        }
    }

    private BuiltinDraft builtinDraft(BuiltinDefinition definition) {
        JSONObject manifest;
        try {
            manifest = JSON.parseObject(readResource(definition.manifestResource()));
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.42"));
        }
        if (manifest == null
                || !Objects.equals(1, manifest.getInteger("formatVersion"))
                || !definition.agentCode().equals(manifest.getString("code"))
                || !validVersion(manifest.getString("version"))
                || !RuntimeAgentRequests.ASSISTANT_LOOP.equals(manifest.getString("executorType"))
                || !RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1.equals(manifest.getString("protocolVersion")))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.41"));
        String base = definition
                .manifestResource()
                .substring(0, definition.manifestResource().length() - "manifest.json".length());
        JSONObject entry = manifest.getJSONObject("entry");
        if (entry == null || !"SP.md".equals(entry.getString("path")))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.43"));
        String systemPrompt = verifiedBuiltinFile(base, entry, "内置Agent SP.md 摘要无效");
        JSONObject manifestPolicy = manifest.getJSONObject("responsePolicy");
        if (manifestPolicy == null
                || !RuntimeAgentRequests.NATIVE_TOOL_STREAM.equals(manifestPolicy.getString("mode"))
                || !Objects.equals(0, manifestPolicy.getInteger("maxRepairAttempts")))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.44"));
        JSONObject schemas = manifest.getJSONObject("schemas");
        if (schemas == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.45"));
        String inputSchema = verifiedBuiltinFile(base, schemas.getJSONObject("input"), "内置Agent输入Schema摘要无效");
        String outputSchema = verifiedBuiltinFile(base, schemas.getJSONObject("output"), "内置Agent输出Schema摘要无效");
        if (!jsonObject(inputSchema) || !jsonObject(outputSchema))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.46"));

        List<String> modelCodes = nativeToolModelCodes();
        if (modelCodes.isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.47"));
        RuntimeAgentRequests.DraftPayload body = new RuntimeAgentRequests.DraftPayload();
        body.setMainMarkdown(systemPrompt);
        body.setSystemPrompt(systemPrompt);
        body.setInstruction(systemPrompt);
        List<RuntimeAgentRequests.PackageResource> packageResources = new ArrayList<>();
        JSONArray manifestResources = manifest.getJSONArray("resources");
        if (manifestResources == null || manifestResources.size() > 64)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.48"));
        for (Object raw : manifestResources) {
            if (!(raw instanceof JSONObject item) || !safeAgentReferencePath(item.getString("path")))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.48"));
            String content = verifiedBuiltinFile(base, item, "内置Agent参考资源摘要无效");
            RuntimeAgentRequests.PackageResource resource = new RuntimeAgentRequests.PackageResource();
            resource.setResourceKey(item.getString("key"));
            resource.setFilePath(item.getString("path"));
            resource.setMimeType(StrUtil.blankToDefault(item.getString("mimeType"), "text/markdown"));
            resource.setContent(content);
            JSONObject route = item.getJSONObject("route");
            if (route == null) route = new JSONObject();
            resource.setRouteJson(route.toJSONString());
            packageResources.add(resource);
        }
        body.setResources(List.copyOf(packageResources));
        body.setExecutorType(RuntimeAgentRequests.ASSISTANT_LOOP);
        body.setProtocolVersion(RuntimeAgentRequests.ASSISTANT_LOOP_NATIVE_V1);
        body.setModelCapabilityCode(TEXT_CHAT);
        body.setDefaultModelCode(modelCodes.get(0));
        body.setSelectableModelCodes(modelCodes);
        body.setCheckpointPolicy("TOOL_BOUNDARY");
        body.setInputSchemaJson(inputSchema);
        body.setOutputSchemaJson(outputSchema);
        RuntimeAgentRequests.ResponsePolicy policy = new RuntimeAgentRequests.ResponsePolicy();
        policy.setMode(RuntimeAgentRequests.NATIVE_TOOL_STREAM);
        policy.setMaxRepairAttempts(0);
        policy.setNativeToolBindingsSchemaVersion(NativeAssistantBindingPolicy.explicitSelector(manifest));
        body.setResponsePolicy(policy);
        body.setSkillBindings(
                builtinSkillBindings(manifestCodes(manifest, "skillCodes", RuntimeAgentRequests.MAX_SKILL_BINDINGS)));
        body.setToolBindings(
                builtinToolBindings(manifestCodes(manifest, "toolCodes", RuntimeAgentRequests.MAX_TOOL_BINDINGS)));
        body.setPackageVersionCode(manifest.getString("version"));
        return new BuiltinDraft(manifest.getString("name"), body);
    }

    private List<RuntimeAgentRequests.SkillBinding> builtinSkillBindings(List<String> requiredCodes) {
        List<RightHandSkill> identities = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .in(RightHandSkill::getSkillCode, requiredCodes)
                .eq(RightHandSkill::getOwnerType, "PLATFORM")
                .eq(RightHandSkill::getVisibility, "PUBLIC")
                .eq(RightHandSkill::getStatus, NORMAL)
                .eq(RightHandSkill::getDelFlag, NORMAL));
        Map<String, RightHandSkill> byCode = identities.stream()
                .collect(Collectors.toMap(RightHandSkill::getSkillCode, Function.identity(), (left, right) -> left));
        if (byCode.size() != requiredCodes.size())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.49"));
        List<Long> currentVersionIds = identities.stream()
                .map(RightHandSkill::getCurrentVersionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandSkillVersion> byVersionId = currentVersionIds.isEmpty()
                ? Map.of()
                : skillVersions.selectBatchIds(currentVersionIds).stream()
                        .collect(Collectors.toMap(
                                RightHandSkillVersion::getId, Function.identity(), (left, right) -> left));
        List<RuntimeAgentRequests.SkillBinding> result = new ArrayList<>();
        for (String code : requiredCodes) {
            RightHandSkill skill = byCode.get(code);
            Long currentVersionId = skill.getCurrentVersionId();
            RightHandSkillVersion version = currentVersionId == null ? null : byVersionId.get(currentVersionId);
            if (version == null
                    || !Objects.equals(version.getSkillId(), skill.getId())
                    || !Objects.equals(currentVersionId, version.getId())
                    || StrUtil.isBlank(version.getPackageDigest()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.50"));
            if (!publicAgentSkillBindingReady(skill, version, version.getPackageDigest()))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.51"));
            RuntimeAgentRequests.SkillBinding binding = new RuntimeAgentRequests.SkillBinding();
            binding.setSkillId(skill.getId());
            binding.setSkillVersionId(version.getId());
            binding.setSkillCode(code);
            binding.setPackageDigest(version.getPackageDigest());
            result.add(binding);
        }
        return result;
    }

    private List<RuntimeAgentRequests.ToolBinding> builtinToolBindings(List<String> requiredCodes) {
        Map<String, RuntimeToolRegistry.Descriptor> registered = tools.options().stream()
                .collect(Collectors.toMap(
                        RuntimeToolRegistry.Descriptor::code,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new));
        List<RuntimeAgentRequests.ToolBinding> result = new ArrayList<>();
        for (String code : requiredCodes) {
            RuntimeToolRegistry.Descriptor descriptor = registered.get(code);
            if (descriptor == null)
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.52"));
            RuntimeAgentRequests.ToolBinding binding = new RuntimeAgentRequests.ToolBinding();
            binding.setToolCode(descriptor.code());
            binding.setContractVersion(descriptor.contractVersion());
            binding.setSchemaDigest(descriptor.schemaDigest());
            result.add(binding);
        }
        return result;
    }

    private List<String> nativeToolModelCodes() {
        List<String> result = new ArrayList<>();
        for (SkillAdminVO.TextModelOption option : modelService.adminOptionsForOutputKind(TEXT_OUTPUT_KIND)) {
            if (option == null || !Boolean.TRUE.equals(option.getAvailable()) || StrUtil.isBlank(option.getModelCode()))
                continue;
            AssistantAgentModelReadinessService.Verification verification = modelReadiness.verify(
                    TEXT_CHAT,
                    option.getModelCode(),
                    List.of(option.getModelCode()),
                    RuntimeAgentRequests.NATIVE_TOOL_STREAM,
                    0);
            if (verification.ready() && !result.contains(option.getModelCode())) {
                result.add(option.getModelCode());
                if (result.size() == 20) break;
            }
        }
        return List.copyOf(result);
    }

    private List<String> manifestCodes(JSONObject manifest, String field, int maximum) {
        JSONArray raw = manifest == null ? null : manifest.getJSONArray(field);
        if (raw == null || raw.isEmpty() || raw.size() > maximum)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.53"));
        List<String> result = new ArrayList<>(raw.size());
        Set<String> unique = new HashSet<>();
        for (int index = 0; index < raw.size(); index++) {
            Object value = raw.get(index);
            if (!(value instanceof String code) || !code.matches("[a-z][a-z0-9._-]{1,99}") || !unique.add(code))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.53"));
            result.add(code);
        }
        return List.copyOf(result);
    }

    private String verifiedBuiltinFile(String base, JSONObject descriptor, String errorMessage) {
        if (descriptor == null
                || !safeBuiltinFilePath(descriptor.getString("path"))
                || descriptor.getString("digest") == null
                || !descriptor.getString("digest").matches("[0-9a-f]{64}")) throw new ServiceException(errorMessage);
        String content = readResource(base + descriptor.getString("path"));
        if (!Objects.equals(descriptor.getString("digest"), SecureUtil.sha256(content)))
            throw new ServiceException(errorMessage);
        return content;
    }

    private boolean safeBuiltinFilePath(String path) {
        return path != null
                && ("SP.md".equals(path) || path.matches("(?:references|schemas)/[a-z0-9][a-z0-9._/-]{0,180}"))
                && !path.contains("..")
                && !path.contains("//");
    }

    private boolean validVersion(String version) {
        return version != null && version.matches(RuntimeAgentRequests.PACKAGE_VERSION_PATTERN);
    }

    static boolean isLegacyCommunityPackage(RightHandRuntimeAgentVersion version, String packageVersionCode) {
        return packageVersionCode != null
                && LEGACY_COMMUNITY_PACKAGE_CODES.contains(packageVersionCode)
                && Objects.equals(version.getVersionCode(), packageVersionCode)
                && FROZEN.equals(version.getPublishStatus())
                && "community-starter".equals(version.getCreateBy());
    }

    private RuntimeAgentViews.BuiltinImportView builtinImportView(
            RightHandRuntimeAgent agent, Long actorId, String state, String message, String builtinPackageVersionCode) {
        RightHandRuntimeAgentDraft draft = actorId == null
                ? null
                : drafts
                        .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                                .eq(RightHandRuntimeAgentDraft::getAgentId, agent.getId())
                                .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                                .eq(RightHandRuntimeAgentDraft::getStatus, EDITING)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        return builtinImportView(agent, draft, state, message, builtinPackageVersionCode);
    }

    private RuntimeAgentViews.BuiltinImportView builtinImportView(
            RightHandRuntimeAgent agent,
            RightHandRuntimeAgentDraft draft,
            String state,
            String message,
            String builtinPackageVersionCode) {
        RuntimeAgentViews.BuiltinImportView view = new RuntimeAgentViews.BuiltinImportView();
        view.setAgentCode(agent.getAgentCode());
        view.setAgentId(agent.getId());
        view.setDraftId(draft == null ? null : draft.getId());
        view.setDraftDigest(draft == null ? null : draft.getDraftDigest());
        view.setDraftPackageVersionCode(
                draft == null ? null : parseDraft(draft.getDraftJson()).getPackageVersionCode());
        view.setBuiltinPackageVersionCode(builtinPackageVersionCode);
        view.setState(state);
        view.setMessage(message);
        return view;
    }

    private RuntimeAgentViews.ModuleBindingView moduleBindingView(
            String moduleCode, RightHandRuntimeModuleAgentBinding binding) {
        RuntimeAgentViews.ModuleBindingView view = new RuntimeAgentViews.ModuleBindingView();
        view.setModuleCode(moduleCode);
        view.setExpectedAgentCode(expectedAgentCode(moduleCode));
        if (binding == null) {
            view.setBindingRevision(0L);
            view.setState("UNBOUND");
            view.setRuntimeAvailability("UNAVAILABLE");
            view.setRuntimeUnavailableReason("未绑定主Agent");
            return view;
        }
        view.setAgentId(binding.getRuntimeAgentId());
        view.setActiveVersionId(binding.getActiveVersionId());
        view.setBindingRevision(binding.getBindingRevision());
        view.setState("BOUND");
        RightHandRuntimeAgent agent =
                binding.getRuntimeAgentId() == null ? null : agents.selectById(binding.getRuntimeAgentId());
        RightHandRuntimeAgentVersion version =
                binding.getActiveVersionId() == null ? null : versions.selectById(binding.getActiveVersionId());
        String invalid = null;
        if (agent == null
                || !ASSISTANT_FAMILY.equals(agent.getAgentFamily())
                || !NORMAL.equals(agent.getDelFlag())
                || !NORMAL.equals(agent.getStatus())) invalid = "Agent未启用";
        else if (!expectedAgentCode(moduleCode).equals(agent.getAgentCode())) invalid = "模块Agent不匹配";
        else if (version == null
                || !NORMAL.equals(version.getDelFlag())
                || !Objects.equals(version.getAgentId(), agent.getId())
                || !Objects.equals(version.getId(), agent.getCurrentVersionId())) invalid = "绑定版本已失效";
        Availability runtime = invalid == null ? activeAvailability(version) : new Availability(false, invalid);
        view.setRuntimeAvailability(runtime.available() ? "AVAILABLE" : "UNAVAILABLE");
        view.setRuntimeUnavailableReason(runtime.reason());
        return view;
    }

    private String expectedAgentCode(String moduleCode) {
        if (moduleRegistry != null && moduleRegistry.agentCode(moduleCode) != null)
            return moduleRegistry.agentCode(moduleCode);
        if (UNIVERSAL.equals(moduleCode)) return UNIVERSAL_AGENT;
        if (SCREENWRITER.equals(moduleCode)) return SCREENWRITER_AGENT;
        if (SPATIAL_PREVIS.equals(moduleCode)) return SPATIAL_PREVIS_AGENT;
        throw new ServiceException(
                Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.54"));
    }

    private String readResource(String path) {
        try (var input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_agent_admin_service.55"));
        }
    }

    private String activeKey(Long agentId, Long actorId) {
        return agentId + ":" + actorId;
    }

    private void touch(RightHandRuntimeAgent agent, String actor, boolean create) {
        Date now = new Date();
        if (create) {
            agent.setCreateBy(actor);
            agent.setCreateTime(now);
        }
        agent.setUpdateBy(actor);
        agent.setUpdateTime(now);
    }

    private record Availability(boolean available, String reason) {}

    private record BuiltinDefinition(String agentCode, String moduleCode, String manifestResource) {}

    private record BuiltinDraft(String name, RuntimeAgentRequests.DraftPayload payload) {}

    private boolean supportsContextPreparation(RuntimeAgentRequests.DraftPayload draft) {
        return RuntimeAgentRequests.ASSISTANT_LOOP.equals(draft.getExecutorType())
                && loopExecutors.isAvailable(draft.getProtocolVersion())
                && loopExecutors.require(draft.getProtocolVersion()).supportsContextPreparation();
    }
}
