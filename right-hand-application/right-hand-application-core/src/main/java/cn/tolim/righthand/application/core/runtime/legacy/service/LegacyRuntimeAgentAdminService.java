package cn.tolim.righthand.application.core.runtime.legacy.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroup;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroupMember;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMapper;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMemberMapper;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentDraft;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentDraftMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeReferenceErrors;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.service.SkillModelConfiguration;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LegacyRuntimeAgentAdminService {
    private static final String NORMAL = "0";
    private static final String DISABLED = "1";
    private static final String LEGACY_FAMILY = LegacyRuntimeAgentRequests.LEGACY_PLAN;
    private final RightHandRuntimeAgentMapper agents;
    private final RightHandRuntimeAgentDraftMapper drafts;
    private final RightHandRuntimeAgentVersionMapper versions;
    private final RightHandRuntimeAgentSkillRefMapper skillRefs;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandBusinessGroupMemberMapper groupMembers;
    private final RightHandBusinessGroupMapper groupMapper;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper skillVersions;
    private final SkillModelService modelService;
    private final ModelReferenceGuard modelReferenceGuard;
    private final RuntimeToolRegistry tools;

    public List<SkillAdminVO.TextModelOption> modelOptions() {
        return modelService.adminOptions();
    }

    public List<JSONObject> skillOptions(Long userId) {
        List<RightHandSkill> candidates = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .select(
                        RightHandSkill::getId,
                        RightHandSkill::getSkillCode,
                        RightHandSkill::getName,
                        RightHandSkill::getCurrentVersionId,
                        RightHandSkill::getOwnerUserId,
                        RightHandSkill::getVisibility)
                .eq(RightHandSkill::getStatus, NORMAL)
                .eq(RightHandSkill::getDelFlag, NORMAL)
                .and(q -> q.eq(RightHandSkill::getVisibility, "PUBLIC").or().eq(RightHandSkill::getOwnerUserId, userId))
                .eq(RightHandSkill::getInvocationScope, "ENTRYPOINT")
                .isNotNull(RightHandSkill::getCurrentVersionId)
                .orderByAsc(RightHandSkill::getId));
        if (candidates.isEmpty()) return List.of();
        Map<Long, RightHandSkillVersion> versionMap = skillVersions
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId,
                                RightHandSkillVersion::getStatus,
                                RightHandSkillVersion::getDelFlag,
                                RightHandSkillVersion::getExecutorType,
                                RightHandSkillVersion::getModelCode)
                        .in(
                                RightHandSkillVersion::getId,
                                candidates.stream()
                                        .map(RightHandSkill::getCurrentVersionId)
                                        .distinct()
                                        .toList()))
                .stream()
                .collect(java.util.stream.Collectors.toMap(RightHandSkillVersion::getId, version -> version));
        return candidates.stream()
                .map(skill -> {
                    RightHandSkillVersion version = versionMap.get(skill.getCurrentVersionId());
                    if (version == null || !NORMAL.equals(version.getStatus()) || !NORMAL.equals(version.getDelFlag()))
                        return null;
                    JSONObject item = new JSONObject();
                    item.put("id", skill.getId());
                    item.put("skillCode", skill.getSkillCode());
                    item.put("name", skill.getName());
                    item.put("visibility", skill.getVisibility());
                    item.put("currentVersionId", skill.getCurrentVersionId());
                    item.put("currentExecutorType", version.getExecutorType());
                    item.put("currentModelCode", version.getModelCode());
                    return item;
                })
                .filter(Objects::nonNull)
                .toList();
    }

    public Page<RightHandRuntimeAgent> page(LegacyRuntimeAgentRequests.Page request) {
        LegacyRuntimeAgentRequests.Page source = request == null ? new LegacyRuntimeAgentRequests.Page() : request;
        return agents.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .select(
                                RightHandRuntimeAgent::getId,
                                RightHandRuntimeAgent::getAgentCode,
                                RightHandRuntimeAgent::getName,
                                RightHandRuntimeAgent::getDescription,
                                RightHandRuntimeAgent::getIconUrl,
                                RightHandRuntimeAgent::getOwnerType,
                                RightHandRuntimeAgent::getOwnerUserId,
                                RightHandRuntimeAgent::getVisibility,
                                RightHandRuntimeAgent::getAgentFamily,
                                RightHandRuntimeAgent::getCurrentVersionId,
                                RightHandRuntimeAgent::getStatus,
                                RightHandRuntimeAgent::getDelFlag,
                                RightHandRuntimeAgent::getUpdateTime)
                        .eq(RightHandRuntimeAgent::getAgentFamily, LEGACY_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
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
    }

    public RightHandRuntimeAgent detail(Long id) {
        return requireAgent(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public RightHandRuntimeAgent create(
            LegacyRuntimeAgentRequests.Create request, Long actorId, String actor, boolean platform) {
        requireAvailableCode(request.getAgentCode());
        RightHandRuntimeAgent agent = new RightHandRuntimeAgent();
        agent.setAgentCode(StrUtil.trim(request.getAgentCode()));
        agent.setName(StrUtil.trim(request.getName()));
        agent.setDescription(StrUtil.trim(request.getDescription()));
        agent.setIconUrl(StrUtil.trim(request.getIconUrl()));
        agent.setOwnerType(platform ? "PLATFORM" : "USER");
        agent.setOwnerUserId(platform ? null : actorId);
        agent.setVisibility(platform ? request.getVisibility() : "PRIVATE");
        agent.setAgentFamily(LEGACY_FAMILY);
        agent.setStatus(DISABLED);
        agent.setDelFlag(NORMAL);
        agent.setCreateBy(actor);
        agent.setCreateTime(new Date());
        agent.setUpdateBy(actor);
        agent.setUpdateTime(new Date());
        try {
            agents.insert(agent);
        } catch (DuplicateKeyException error) {
            requireAvailableCode(request.getAgentCode());
            throw new ServiceException("Agent code already exists", 409);
        }
        if (request.getTemplateVersionId() != null) {
            RightHandRuntimeAgentVersion source = requireVersion(request.getTemplateVersionId());
            RightHandRuntimeAgent sourceIdentity = requireAgent(source.getAgentId());
            if (!"PUBLIC".equals(sourceIdentity.getVisibility())
                    && !Objects.equals(sourceIdentity.getOwnerUserId(), actorId)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.1"));
            }
            LegacyRuntimeAgentRequests.DraftPayload seed = definition(source);
            seed.setAgentId(agent.getId());
            seed.setBaseVersionId(null);
            saveDraft(seed, null, null, actorId, actor);
        }
        return agent;
    }

    @Transactional(rollbackFor = Exception.class)
    public void editIdentity(LegacyRuntimeAgentRequests.Identity request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getId());
        agent.setName(StrUtil.trim(request.getName()));
        agent.setDescription(StrUtil.trim(request.getDescription()));
        agent.setIconUrl(StrUtil.trim(request.getIconUrl()));
        if (request.getVisibility() != null) agent.setVisibility(request.getVisibility());
        agent.setUpdateBy(actor);
        agent.setUpdateTime(new Date());
        agents.updateById(agent);
    }

    @Transactional(rollbackFor = Exception.class)
    public void status(LegacyRuntimeAgentRequests.Status request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getId());
        if (NORMAL.equals(request.getStatus()) && agent.getCurrentVersionId() != null)
            definition(requireVersion(agent.getCurrentVersionId()));
        if (NORMAL.equals(request.getStatus()) && agent.getCurrentVersionId() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.2"));
        agent.setStatus(request.getStatus());
        agent.setUpdateBy(actor);
        agent.setUpdateTime(new Date());
        agents.updateById(agent);
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long id, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(id);
        long groups = groupMembers.selectCount(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                .eq(RightHandBusinessGroupMember::getMemberType, "AGENT")
                .eq(RightHandBusinessGroupMember::getMemberId, id)
                .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL));
        long active = runs.selectCount(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                .eq(RightHandRuntimeRun::getMemberType, "AGENT")
                .eq(RightHandRuntimeRun::getMemberId, id)
                .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                .eq(RightHandRuntimeRun::getDelFlag, NORMAL));
        if (groups > 0 || active > 0) {
            List<DependencyReference> refs = new ArrayList<>();
            for (RightHandBusinessGroupMember member :
                    groupMembers.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                            .eq(RightHandBusinessGroupMember::getMemberType, "AGENT")
                            .eq(RightHandBusinessGroupMember::getMemberId, id)
                            .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                            .orderByAsc(RightHandBusinessGroupMember::getId)
                            .last("limit 100 FOR SHARE"))) {
                RightHandBusinessGroup group = groupMapper.selectById(member.getGroupId());
                refs.add(RuntimeReferenceErrors.reference(
                        "BUSINESS_GROUP",
                        member.getGroupId(),
                        group == null ? null : group.getGroupCode(),
                        group == null ? null : group.getName(),
                        null,
                        "GROUP_MEMBER",
                        "right-hand/businessGroup/index"));
            }
            if (refs.size() < 100) {
                for (RightHandRuntimeRun run : runs.selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(RightHandRuntimeRun::getId, RightHandRuntimeRun::getVersionId)
                        .eq(RightHandRuntimeRun::getMemberType, "AGENT")
                        .eq(RightHandRuntimeRun::getMemberId, id)
                        .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .orderByAsc(RightHandRuntimeRun::getId)
                        .last("limit " + (100 - refs.size()) + " FOR SHARE")))
                    refs.add(RuntimeReferenceErrors.reference(
                            "ACTIVE_RUN",
                            run.getId(),
                            agent.getAgentCode(),
                            agent.getName(),
                            String.valueOf(run.getVersionId()),
                            "EXECUTION",
                            "right-hand/runtimeAgent/index"));
            }
            RuntimeReferenceErrors.reject(refs, groups + active);
        }
        agent.setStatus(DISABLED);
        agent.setDelFlag("1");
        agent.setUpdateBy(actor);
        agent.setUpdateTime(new Date());
        agents.updateById(agent);
    }

    public Page<RightHandRuntimeAgentVersion> versions(LegacyRuntimeAgentRequests.VersionPage request) {
        requireAgent(request.getAgentId());
        return versions.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                        .select(
                                RightHandRuntimeAgentVersion::getId,
                                RightHandRuntimeAgentVersion::getAgentId,
                                RightHandRuntimeAgentVersion::getVersionCode,
                                RightHandRuntimeAgentVersion::getPublishStatus,
                                RightHandRuntimeAgentVersion::getPackageDigest,
                                RightHandRuntimeAgentVersion::getStatus,
                                RightHandRuntimeAgentVersion::getCreateBy,
                                RightHandRuntimeAgentVersion::getCreateTime)
                        .eq(RightHandRuntimeAgentVersion::getAgentId, request.getAgentId())
                        .eq(RightHandRuntimeAgentVersion::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeAgentVersion::getId));
    }

    public RightHandRuntimeAgentVersion version(Long id) {
        return requireVersion(id);
    }

    public JSONObject draft(Long agentId, Long baseVersionId, Long actorId) {
        RightHandRuntimeAgent agent = requireAgent(agentId);
        RightHandRuntimeAgentDraft editing = drafts
                .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                        .eq(RightHandRuntimeAgentDraft::getAgentId, agentId)
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                        .eq(RightHandRuntimeAgentDraft::getStatus, "EDITING"))
                .stream()
                .findFirst()
                .orElse(null);
        if (editing != null) return draftView(agent, editing, JSON.parseObject(editing.getDraftJson()));
        RightHandRuntimeAgentVersion source = baseVersionId == null
                ? (agent.getCurrentVersionId() == null ? null : requireVersion(agent.getCurrentVersionId()))
                : requireVersion(baseVersionId);
        if (source != null && !Objects.equals(source.getAgentId(), agentId))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.3"));
        LegacyRuntimeAgentRequests.DraftPayload payload =
                source == null ? new LegacyRuntimeAgentRequests.DraftPayload() : definition(source);
        payload.setAgentId(agentId);
        payload.setBaseVersionId(source == null ? null : source.getId());
        JSONObject result = JSON.parseObject(JSON.toJSONString(payload));
        return draftView(agent, null, result);
    }

    @Transactional(rollbackFor = Exception.class)
    public JSONObject saveDraft(
            LegacyRuntimeAgentRequests.DraftPayload payload,
            Long draftId,
            String expectedDigest,
            Long actorId,
            String actor) {
        RightHandRuntimeAgent agent = requireAgent(payload.getAgentId());
        if (payload.getBaseVersionId() != null) {
            RightHandRuntimeAgentVersion base = requireVersion(payload.getBaseVersionId());
            if (!Objects.equals(base.getAgentId(), agent.getId()))
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.3"));
        }
        LegacyRuntimeAgentRequests.DraftPayload editable =
                JSON.parseObject(JSON.toJSONString(payload), LegacyRuntimeAgentRequests.DraftPayload.class);
        JSONObject body = JSON.parseObject(JSON.toJSONString(editable));
        String canonical = body.toJSONString();
        String digest = SecureUtil.sha256(canonical);
        RightHandRuntimeAgentDraft draft;
        if (draftId == null) {
            draft = drafts
                    .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                            .eq(RightHandRuntimeAgentDraft::getAgentId, agent.getId())
                            .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                            .eq(RightHandRuntimeAgentDraft::getStatus, "EDITING")
                            .last("limit 1 FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (draft != null && !Objects.equals(draft.getDraftDigest(), digest))
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.4"));
            if (draft == null) {
                draft = new RightHandRuntimeAgentDraft();
                draft.setAgentId(agent.getId());
                draft.setOwnerUserId(actorId);
                draft.setActiveKey(actorId + ":" + agent.getId());
                draft.setBaseVersionId(payload.getBaseVersionId());
                draft.setDraftJson(canonical);
                draft.setDraftDigest(digest);
                draft.setStatus("EDITING");
                draft.setCreateBy(actor);
                draft.setCreateTime(new Date());
                draft.setUpdateBy(actor);
                draft.setUpdateTime(new Date());
                try {
                    drafts.insert(draft);
                } catch (DuplicateKeyException error) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.5"));
                }
            }
        } else {
            draft = drafts
                    .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                            .eq(RightHandRuntimeAgentDraft::getId, draftId)
                            .eq(RightHandRuntimeAgentDraft::getAgentId, agent.getId())
                            .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                            .eq(RightHandRuntimeAgentDraft::getStatus, "EDITING")
                            .last("limit 1 FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (draft == null)
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.6"));
            if (!Objects.equals(draft.getDraftDigest(), digest)
                    && !Objects.equals(draft.getDraftDigest(), expectedDigest))
                throw new ServiceException(Messages.get(
                        "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.7"));
            draft.setBaseVersionId(payload.getBaseVersionId());
            draft.setDraftJson(canonical);
            draft.setDraftDigest(digest);
            draft.setUpdateBy(actor);
            draft.setUpdateTime(new Date());
            drafts.updateById(draft);
        }
        return draftView(agent, draft, body);
    }

    public JSONObject validate(LegacyRuntimeAgentRequests.DraftPayload payload) {
        requireAgent(payload == null ? null : payload.getAgentId());
        JSONObject result = new JSONObject();
        List<Map<String, String>> errors = new ArrayList<>();
        if (!isLegacyExecutor(payload.getExecutorType()))
            errors.add(Map.of("field", "executorType", "message", "Legacy executor type is invalid"));
        if ("SKILL_ORCHESTRATOR".equals(payload.getExecutorType())) {
            if (!"TEXT".equals(payload.getOutputKind()))
                errors.add(Map.of("field", "outputKind", "message", "委托编排 Skill 仅支持文本输出"));
            if (StrUtil.isBlank(payload.getDelegatedSkillCode())) {
                errors.add(Map.of("field", "delegatedSkillCode", "message", "请选择编排 Skill"));
            } else {
                RightHandSkill delegated = skills
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .eq(RightHandSkill::getSkillCode, payload.getDelegatedSkillCode())
                                .eq(RightHandSkill::getStatus, NORMAL)
                                .eq(RightHandSkill::getDelFlag, NORMAL)
                                .last("limit 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                RightHandSkillVersion selected = delegated == null || delegated.getCurrentVersionId() == null
                        ? null
                        : skillVersions.selectById(delegated.getCurrentVersionId());
                if (selected == null
                        || !"ORCHESTRATOR".equals(selected.getExecutorType())
                        || !NORMAL.equals(selected.getStatus())
                        || !NORMAL.equals(selected.getDelFlag()))
                    errors.add(Map.of("field", "delegatedSkillCode", "message", "编排 Skill 未激活"));
                else if (!"PUBLIC".equals(delegated.getVisibility()))
                    errors.add(Map.of("field", "delegatedSkillCode", "message", "委托编排 Skill 须为 PUBLIC"));
                else if (!SkillModelConfiguration.from(selected)
                        .selectableModelCodes()
                        .containsAll(payload.getSelectableModelCodes()))
                    errors.add(Map.of("field", "selectableModelCodes", "message", "委托模型须属于编排 Skill 的模型池"));
            }
            if (!payload.getSteps().isEmpty()
                    || !payload.getAllowedSkillCodes().isEmpty()
                    || !payload.getAllowedToolCodes().isEmpty())
                errors.add(Map.of("field", "steps", "message", "委托编排由固定 Skill 版本执行，不配置通用步骤"));
        }
        Set<String> codes = new LinkedHashSet<>(payload.getSelectableModelCodes());
        if (codes.size() != payload.getSelectableModelCodes().size() || !codes.contains(payload.getDefaultModelCode()))
            errors.add(Map.of("field", "defaultModelCode", "message", "默认模型须属于无重复的可选文本模型"));
        if (modelService.activeModels(codes, payload.getOutputKind()).size() != codes.size())
            errors.add(Map.of("field", "selectableModelCodes", "message", "存在停用或非文本模型"));
        if (payload.getSteps().size() > payload.getMaxSteps())
            errors.add(Map.of("field", "steps", "message", "步骤数量超过预算"));
        long modelCalls = payload.getSteps().stream()
                .filter(step -> !"TOOL".equals(step.getKind()))
                .count();
        if (modelCalls > payload.getMaxTaskCount())
            errors.add(Map.of("field", "maxTaskCount", "message", "模型步骤超过任务预算"));
        Set<String> uniqueStepKeys = new LinkedHashSet<>();
        for (int i = 0; i < payload.getSteps().size(); i++) {
            LegacyRuntimeAgentRequests.Step step = payload.getSteps().get(i);
            String field = "steps[" + i + "]";
            if (!uniqueStepKeys.add(step.getStepKey()))
                errors.add(Map.of("field", field + ".stepKey", "message", "步骤编码重复"));
            if ("TOOL".equals(step.getKind())
                    && (!payload.getAllowedToolCodes().contains(step.getToolCode())
                            || !tools.supports(step.getToolCode())))
                errors.add(Map.of("field", field + ".toolCode", "message", "Tool 未授权或未注册"));
            if ("SKILL".equals(step.getKind())
                    && !payload.getAllowedSkillCodes().contains(step.getSkillCode()))
                errors.add(Map.of("field", field + ".skillCode", "message", "Skill 未授权"));
            if ("MODEL".equals(step.getKind())
                    && (StrUtil.isNotBlank(step.getToolCode()) || StrUtil.isNotBlank(step.getSkillCode())))
                errors.add(Map.of("field", field, "message", "模型步骤不能绑定 Tool 或 Skill"));
        }
        for (String code : payload.getAllowedToolCodes()) {
            if (!tools.supports(code)) errors.add(Map.of("field", "allowedToolCodes", "message", "Tool 未注册"));
        }
        if (!payload.getAllowedSkillCodes().isEmpty()) {
            List<RightHandSkill> found = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                    .select(
                            RightHandSkill::getSkillCode,
                            RightHandSkill::getStatus,
                            RightHandSkill::getDelFlag,
                            RightHandSkill::getCurrentVersionId)
                    .in(RightHandSkill::getSkillCode, payload.getAllowedSkillCodes())
                    .eq(RightHandSkill::getStatus, NORMAL)
                    .eq(RightHandSkill::getDelFlag, NORMAL)
                    .isNotNull(RightHandSkill::getCurrentVersionId));
            if (found.size() != new LinkedHashSet<>(payload.getAllowedSkillCodes()).size())
                errors.add(Map.of("field", "allowedSkillCodes", "message", "存在未发布或停用 Skill"));
        }
        result.put("valid", errors.isEmpty());
        result.put("errors", errors);
        result.put("draftDigest", SecureUtil.sha256(JSON.toJSONString(payload)));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public RightHandRuntimeAgentVersion publish(
            LegacyRuntimeAgentRequests.Publish request, Long actorId, String actor) {
        RightHandRuntimeAgentDraft draft = drafts
                .selectList(Wrappers.<RightHandRuntimeAgentDraft>lambdaQuery()
                        .eq(RightHandRuntimeAgentDraft::getId, request.getDraftId())
                        .eq(RightHandRuntimeAgentDraft::getOwnerUserId, actorId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (draft == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.6"));
        if ("PUBLISHED".equals(draft.getStatus())) {
            JSONObject receipt = JSON.parseObject(draft.getDraftJson());
            if (Objects.equals(receipt.getString("sourceDraftDigest"), request.getDraftDigest())
                    && Objects.equals(receipt.getString("versionCode"), request.getVersionCode()))
                return requireVersion(receipt.getLong("publishedVersionId"));
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.8"));
        }
        if (!"EDITING".equals(draft.getStatus()) || !Objects.equals(draft.getDraftDigest(), request.getDraftDigest()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.7"));
        RightHandRuntimeAgent agent = requireAgentForUpdate(draft.getAgentId());
        LegacyRuntimeAgentRequests.DraftPayload payload =
                JSON.parseObject(draft.getDraftJson(), LegacyRuntimeAgentRequests.DraftPayload.class);
        if (!Boolean.TRUE.equals(validate(payload).getBoolean("valid")))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.9"));
        List<Long> modelIds =
                modelService.activeModels(payload.getSelectableModelCodes(), payload.getOutputKind()).values().stream()
                        .map(RightHandAiModel::getId)
                        .toList();
        modelReferenceGuard.lockModels(modelIds);
        if (modelService
                        .activeModels(payload.getSelectableModelCodes(), payload.getOutputKind())
                        .size()
                != payload.getSelectableModelCodes().size())
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.10"));
        Set<String> pinnedCodes = new LinkedHashSet<>(payload.getAllowedSkillCodes());
        if ("SKILL_ORCHESTRATOR".equals(payload.getExecutorType())) pinnedCodes.add(payload.getDelegatedSkillCode());
        List<RightHandSkill> children = pinnedCodes.isEmpty()
                ? List.of()
                : skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .in(RightHandSkill::getSkillCode, pinnedCodes)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkill::getId)
                        .last("FOR UPDATE"));
        if (children.size() != pinnedCodes.size()
                || children.stream()
                        .anyMatch(child -> !NORMAL.equals(child.getStatus())
                                || child.getCurrentVersionId() == null
                                || !("PUBLIC".equals(child.getVisibility())
                                        || Objects.equals(child.getOwnerUserId(), actorId))))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.11"));
        if ("SKILL_ORCHESTRATOR".equals(payload.getExecutorType())) {
            RightHandSkill delegated = children.stream()
                    .filter(child -> Objects.equals(child.getSkillCode(), payload.getDelegatedSkillCode()))
                    .findFirst()
                    .orElse(null);
            RightHandSkillVersion pinned =
                    delegated == null ? null : skillVersions.selectById(delegated.getCurrentVersionId());
            if (pinned == null
                    || !"ORCHESTRATOR".equals(pinned.getExecutorType())
                    || !NORMAL.equals(pinned.getStatus())
                    || !NORMAL.equals(pinned.getDelFlag()))
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.12"),
                        409);
        }
        if (versions.selectCount(Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                        .eq(RightHandRuntimeAgentVersion::getAgentId, agent.getId())
                        .eq(RightHandRuntimeAgentVersion::getVersionCode, request.getVersionCode()))
                > 0)
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.13"));
        RightHandRuntimeAgentVersion version = new RightHandRuntimeAgentVersion();
        version.setAgentId(agent.getId());
        version.setVersionCode(request.getVersionCode());
        version.setPublishStatus("PRIVATE");
        version.setInstruction(payload.getInstruction());
        version.setModelConfigJson(JSON.toJSONString(Map.of(
                "defaultModelCode",
                payload.getDefaultModelCode(),
                "selectableModelCodes",
                payload.getSelectableModelCodes())));
        version.setInputSchemaJson("{}");
        version.setOutputSchemaJson("{}");
        version.setDefinitionJson(JSON.toJSONString(payload));
        version.setPackageDigest(SecureUtil.sha256(
                agent.getAgentCode() + "|" + request.getVersionCode() + "|" + version.getDefinitionJson()));
        version.setStatus(NORMAL);
        version.setDelFlag(NORMAL);
        version.setCreateBy(actor);
        version.setCreateTime(new Date());
        version.setUpdateBy(actor);
        version.setUpdateTime(new Date());
        try {
            versions.insert(version);
        } catch (DuplicateKeyException error) {
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.14"));
        }
        for (RightHandSkill child : children) {
            RightHandSkillVersion pinned = skillVersions.selectById(child.getCurrentVersionId());
            if (pinned == null
                    || !NORMAL.equals(pinned.getStatus())
                    || !NORMAL.equals(pinned.getDelFlag())
                    || StrUtil.isBlank(pinned.getPackageDigest()))
                throw new ServiceException("SKILL_VERSION_DIGEST_MISSING", 409);
            RightHandRuntimeAgentSkillRef ref = new RightHandRuntimeAgentSkillRef();
            ref.setAgentVersionId(version.getId());
            ref.setSkillId(child.getId());
            ref.setSkillVersionId(pinned.getId());
            ref.setSkillCode(child.getSkillCode());
            ref.setPackageDigest(pinned.getPackageDigest());
            skillRefs.insert(ref);
        }
        draft.setStatus("PUBLISHED");
        draft.setActiveKey(null);
        draft.setDraftJson(JSON.toJSONString(Map.of(
                "publishedVersionId",
                version.getId(),
                "versionCode",
                version.getVersionCode(),
                "sourceDraftDigest",
                request.getDraftDigest())));
        draft.setDraftDigest(SecureUtil.sha256(draft.getDraftJson()));
        draft.setUpdateBy(actor);
        draft.setUpdateTime(new Date());
        drafts.updateById(draft);
        return version;
    }

    @Transactional(rollbackFor = Exception.class)
    public void activate(LegacyRuntimeAgentRequests.Activate request, String actor) {
        RightHandRuntimeAgent agent = requireAgentForUpdate(request.getAgentId());
        RightHandRuntimeAgentVersion version = requireVersion(request.getVersionId());
        if (!Objects.equals(version.getAgentId(), agent.getId()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.15"));
        if (Objects.equals(agent.getCurrentVersionId(), version.getId())) return;
        if (!Objects.equals(agent.getCurrentVersionId(), request.getExpectedCurrentVersionId()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.16"));
        if (!NORMAL.equals(version.getStatus()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.17"));
        LegacyRuntimeAgentRequests.DraftPayload definition = definition(version);
        List<Long> modelIds =
                modelService
                        .activeModels(definition.getSelectableModelCodes(), definition.getOutputKind())
                        .values()
                        .stream()
                        .map(RightHandAiModel::getId)
                        .toList();
        modelReferenceGuard.lockModels(modelIds);
        if (modelService
                        .activeModels(definition.getSelectableModelCodes(), definition.getOutputKind())
                        .size()
                != definition.getSelectableModelCodes().size())
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.18"));
        agent.setCurrentVersionId(version.getId());
        agent.setUpdateBy(actor);
        agent.setUpdateTime(new Date());
        agents.updateById(agent);
    }

    public Page<RightHandRuntimeRun> runs(LegacyRuntimeAgentRequests.RunPage request) {
        LegacyRuntimeAgentRequests.RunPage source =
                request == null ? new LegacyRuntimeAgentRequests.RunPage() : request;
        return runs.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(
                                RightHandRuntimeRun::getId, RightHandRuntimeRun::getUserId,
                                RightHandRuntimeRun::getMemberId, RightHandRuntimeRun::getVersionId,
                                RightHandRuntimeRun::getModelCode, RightHandRuntimeRun::getOutputKind,
                                RightHandRuntimeRun::getMediaTaskId, RightHandRuntimeRun::getStatus,
                                RightHandRuntimeRun::getErrorMessage, RightHandRuntimeRun::getCreateTime)
                        .eq(RightHandRuntimeRun::getMemberType, "AGENT")
                        .isNull(RightHandRuntimeRun::getSessionId)
                        .isNotNull(RightHandRuntimeRun::getMemberId)
                        .isNotNull(RightHandRuntimeRun::getVersionId)
                        .apply("EXISTS (SELECT 1 FROM right_hand_runtime_agent a "
                                + "WHERE a.id=right_hand_runtime_run.member_id "
                                + "AND a.agent_family='LEGACY_PLAN' AND a.del_flag='0')")
                        .eq(source.getAgentId() != null, RightHandRuntimeRun::getMemberId, source.getAgentId())
                        .eq(source.getUserId() != null, RightHandRuntimeRun::getUserId, source.getUserId())
                        .eq(source.getStatus() != null, RightHandRuntimeRun::getStatus, source.getStatus())
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .orderByDesc(RightHandRuntimeRun::getId));
    }

    public RightHandRuntimeAgent requireAgent(Long id) {
        if (id == null || id <= 0)
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.19"));
        RightHandRuntimeAgent result = agents.selectById(id);
        if (result == null || !NORMAL.equals(result.getDelFlag()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.20"));
        requireLegacyFamily(result);
        return result;
    }

    public RightHandRuntimeAgentVersion requireVersion(Long id) {
        if (id == null || id <= 0)
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.21"));
        RightHandRuntimeAgentVersion result = versions.selectById(id);
        if (result == null || !NORMAL.equals(result.getDelFlag()))
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.22"));
        requireAgent(result.getAgentId());
        return result;
    }

    public LegacyRuntimeAgentRequests.DraftPayload definition(RightHandRuntimeAgentVersion version) {
        JSONObject raw;
        try {
            raw = JSON.parseObject(version.getDefinitionJson());
        } catch (RuntimeException error) {
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.23"));
        }
        String executorType = raw == null ? null : raw.getString("executorType");
        String protocolVersion = raw == null ? null : raw.getString("protocolVersion");
        if (!isLegacyExecutor(executorType) || StrUtil.isNotBlank(protocolVersion))
            throw new ServiceException("AGENT_FAMILY_DEFINITION_MISMATCH", 409);
        return raw.toJavaObject(LegacyRuntimeAgentRequests.DraftPayload.class);
    }

    private static boolean isLegacyExecutor(String executorType) {
        return "MODEL_PLAN".equals(executorType) || "SKILL_ORCHESTRATOR".equals(executorType);
    }

    private RightHandRuntimeAgent requireAgentForUpdate(Long id) {
        RightHandRuntimeAgent result = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .eq(RightHandRuntimeAgent::getId, id)
                        .eq(RightHandRuntimeAgent::getAgentFamily, LEGACY_FAMILY)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (result == null)
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.20"));
        return result;
    }

    private void requireLegacyFamily(RightHandRuntimeAgent agent) {
        if (agent == null || !LEGACY_FAMILY.equals(agent.getAgentFamily()))
            throw new ServiceException("AGENT_FAMILY_MISMATCH", 409);
    }

    private void requireAvailableCode(String agentCode) {
        RightHandRuntimeAgent existing = agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .select(RightHandRuntimeAgent::getId, RightHandRuntimeAgent::getAgentFamily)
                        .eq(RightHandRuntimeAgent::getAgentCode, StrUtil.trim(agentCode))
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing == null) return;
        if (!LEGACY_FAMILY.equals(existing.getAgentFamily()))
            throw new ServiceException("AGENT_CODE_FAMILY_CONFLICT", 409);
        throw new ServiceException("Agent code already exists", 409);
    }

    private static JSONObject draftView(
            RightHandRuntimeAgent agent, RightHandRuntimeAgentDraft draft, JSONObject body) {
        JSONObject result = new JSONObject(body);
        result.put("agentCode", agent.getAgentCode());
        result.put("draftId", draft == null ? null : draft.getId());
        result.put("draftDigest", draft == null ? SecureUtil.sha256(body.toJSONString()) : draft.getDraftDigest());
        result.put("updateTime", draft == null ? null : draft.getUpdateTime());
        return result;
    }
}
