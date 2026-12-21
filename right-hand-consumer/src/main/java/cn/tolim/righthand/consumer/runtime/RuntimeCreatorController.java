package cn.tolim.righthand.consumer.runtime;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentDraft;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.legacy.service.LegacyRuntimeAgentAdminService;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentDraftMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillDraft;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillDraftMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.service.ISkillAdminService;
import cn.tolim.righthand.application.core.skill.service.ISkillPackageAdminService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/runtime/creator")
public class RuntimeCreatorController {
    private final ISkillAdminService skillAdmin;
    private final ISkillPackageAdminService skillPackages;
    private final RightHandSkillMapper skills;
    private final RightHandSkillDraftMapper skillDrafts;
    private final LegacyRuntimeAgentAdminService agents;
    private final RightHandRuntimeAgentDraftMapper agentDrafts;
    private final RightHandRuntimeAgentMapper agentMapper;

    @PostMapping("/skill/list")
    public AjaxResult ownSkills(@Valid @RequestBody(required = false) SkillAdminRequests.PageRequest request) {
        SkillAdminRequests.PageRequest source = request == null ? new SkillAdminRequests.PageRequest() : request;
        if (source.getStatus() != null && !Set.of("0", "1").contains(source.getStatus()))
            throw new ServiceException(Messages.get("error.consumer.runtime.runtime_creator_controller.1"));
        if (source.getKeyword() != null && source.getKeyword().length() > 100)
            throw new ServiceException(Messages.get("error.consumer.runtime.runtime_creator_controller.2"));
        int pageNum = source.getPageNum() == null ? 1 : source.getPageNum();
        int pageSize = source.getPageSize() == null ? 20 : source.getPageSize();
        Page<RightHandSkill> page = skills.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.<RightHandSkill>lambdaQuery()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getName,
                                RightHandSkill::getDescription,
                                RightHandSkill::getIconUrl,
                                RightHandSkill::getVisibility,
                                RightHandSkill::getInvocationScope,
                                RightHandSkill::getExecutorType,
                                RightHandSkill::getModelCode,
                                RightHandSkill::getCurrentVersionId,
                                RightHandSkill::getStatus,
                                RightHandSkill::getUpdateTime)
                        .eq(RightHandSkill::getOwnerType, "USER")
                        .eq(RightHandSkill::getOwnerUserId, SecurityUtils.getUserId())
                        .eq(RightHandSkill::getDelFlag, "0")
                        .eq(source.getStatus() != null, RightHandSkill::getStatus, source.getStatus())
                        .and(
                                source.getKeyword() != null
                                        && !source.getKeyword().isBlank(),
                                q -> q.like(RightHandSkill::getName, source.getKeyword())
                                        .or()
                                        .like(RightHandSkill::getSkillCode, source.getKeyword()))
                        .orderByDesc(RightHandSkill::getId));
        return AjaxResult.success(ownPage(page));
    }

    @PostMapping("/skill/version/list")
    public AjaxResult ownSkillVersions(@Valid @RequestBody SkillPackageAdminRequests.VersionPageRequest request) {
        requireOwnedSkill(request.getSkillId());
        if (request.getPageNum() == null) request.setPageNum(1);
        if (request.getPageSize() == null) request.setPageSize(20);
        var versions = skillPackages.listVersions(request);
        JSONObject result = new JSONObject();
        result.put("items", versions.getData());
        result.put("total", versions.getTotal());
        result.put("pageNum", request.getPageNum());
        result.put("pageSize", request.getPageSize());
        result.put("currentVersionId", versions.getCurrentVersionId());
        return AjaxResult.success(result);
    }

    @PostMapping("/agent/list")
    public AjaxResult ownAgents(@Valid @RequestBody(required = false) LegacyRuntimeAgentRequests.Page request) {
        LegacyRuntimeAgentRequests.Page source = request == null ? new LegacyRuntimeAgentRequests.Page() : request;
        int pageNum = source.getPageNum() == null ? 1 : source.getPageNum();
        int pageSize = source.getPageSize() == null ? 20 : source.getPageSize();
        Page<RightHandRuntimeAgent> page = agentMapper.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .select(
                                RightHandRuntimeAgent::getId,
                                RightHandRuntimeAgent::getAgentCode,
                                RightHandRuntimeAgent::getName,
                                RightHandRuntimeAgent::getDescription,
                                RightHandRuntimeAgent::getIconUrl,
                                RightHandRuntimeAgent::getVisibility,
                                RightHandRuntimeAgent::getAgentFamily,
                                RightHandRuntimeAgent::getCurrentVersionId,
                                RightHandRuntimeAgent::getStatus,
                                RightHandRuntimeAgent::getUpdateTime)
                        .eq(RightHandRuntimeAgent::getOwnerType, "USER")
                        .eq(RightHandRuntimeAgent::getOwnerUserId, SecurityUtils.getUserId())
                        .eq(RightHandRuntimeAgent::getAgentFamily, LegacyRuntimeAgentRequests.LEGACY_PLAN)
                        .eq(RightHandRuntimeAgent::getDelFlag, "0")
                        .eq(source.getStatus() != null, RightHandRuntimeAgent::getStatus, source.getStatus())
                        .and(
                                source.getKeyword() != null
                                        && !source.getKeyword().isBlank(),
                                q -> q.like(RightHandRuntimeAgent::getName, source.getKeyword())
                                        .or()
                                        .like(RightHandRuntimeAgent::getAgentCode, source.getKeyword()))
                        .orderByDesc(RightHandRuntimeAgent::getId));
        return AjaxResult.success(ownPage(page));
    }

    @PostMapping("/agent/version/list")
    public AjaxResult ownAgentVersions(@Valid @RequestBody LegacyRuntimeAgentRequests.VersionPage request) {
        RightHandRuntimeAgent owner = requireOwnedAgent(request.getAgentId());
        if (request.getPageNum() == null) request.setPageNum(1);
        if (request.getPageSize() == null) request.setPageSize(20);
        Page<?> page = agents.versions(request);
        JSONObject result = ownPage(page);
        result.put("currentVersionId", owner.getCurrentVersionId());
        return AjaxResult.success(result);
    }

    private static JSONObject ownPage(Page<?> page) {
        JSONObject result = new JSONObject();
        result.put("items", page.getRecords());
        result.put("total", page.getTotal());
        result.put("pageNum", page.getCurrent());
        result.put("pageSize", page.getSize());
        return result;
    }

    @PostMapping("/skill/draft/detail")
    public AjaxResult skillDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftRequest request) {
        requireOwnedSkill(request.getSkillId());
        return AjaxResult.success(
                skillPackages.getDraft(request.getSkillId(), request.getBaseVersionId(), SecurityUtils.getUserId()));
    }

    @PostMapping("/skill/draft/save")
    public AjaxResult saveSkillDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftSaveRequest request) {
        requireOwnedSkill(request.getSkillId());
        return AjaxResult.success(
                skillPackages.saveDraft(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/skill/draft/validate")
    public AjaxResult validateSkillDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftValidateRequest request) {
        requireOwnedSkill(request.getSkillId());
        return AjaxResult.success(skillPackages.validateDraft(request));
    }

    @PostMapping("/skill/draft/publish")
    public AjaxResult publishSkill(@Valid @RequestBody SkillPackageAdminRequests.DraftPublishRequest request) {
        RightHandSkillDraft draft = skillDrafts.selectById(request.getDraftId());
        if (draft == null)
            throw new ServiceException(Messages.get("error.consumer.runtime.runtime_creator_controller.3"));
        requireOwnedSkill(draft.getSkillId());
        return AjaxResult.success(
                skillPackages.publish(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/skill/version/activate")
    public AjaxResult activateSkill(@Valid @RequestBody SkillPackageAdminRequests.VersionActivateRequest request) {
        requireOwnedSkill(request.getSkillId());
        skillPackages.activate(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PostMapping("/skill/status")
    public AjaxResult skillStatus(@Valid @RequestBody SkillAdminRequests.StatusRequest request) {
        requireOwnedSkill(request.getId());
        skillAdmin.updateStatus(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PostMapping("/agent/create")
    public AjaxResult createAgent(@Valid @RequestBody LegacyRuntimeAgentRequests.Create request) {
        request.setVisibility("PRIVATE");
        return AjaxResult.success(
                agents.create(request, SecurityUtils.getUserId(), SecurityUtils.getUsername(), false));
    }

    @PostMapping("/agent/draft/detail")
    public AjaxResult agentDraft(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftDetail request) {
        requireOwnedAgent(request.getAgentId());
        return AjaxResult.success(
                agents.draft(request.getAgentId(), request.getBaseVersionId(), SecurityUtils.getUserId()));
    }

    @PostMapping("/agent/draft/save")
    public AjaxResult saveAgentDraft(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftSave request) {
        requireOwnedAgent(request.getAgentId());
        return AjaxResult.success(agents.saveDraft(
                request,
                request.getDraftId(),
                request.getDraftDigest(),
                SecurityUtils.getUserId(),
                SecurityUtils.getUsername()));
    }

    @PostMapping("/agent/draft/validate")
    public AjaxResult validateAgentDraft(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftPayload request) {
        requireOwnedAgent(request.getAgentId());
        return AjaxResult.success(agents.validate(request));
    }

    @PostMapping("/agent/draft/publish")
    public AjaxResult publishAgent(@Valid @RequestBody LegacyRuntimeAgentRequests.Publish request) {
        RightHandRuntimeAgentDraft draft = agentDrafts.selectById(request.getDraftId());
        if (draft == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.legacy.service.legacy_runtime_agent_admin_service.6"));
        requireOwnedAgent(draft.getAgentId());
        return AjaxResult.success(agents.publish(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/agent/version/activate")
    public AjaxResult activateAgent(@Valid @RequestBody LegacyRuntimeAgentRequests.Activate request) {
        requireOwnedAgent(request.getAgentId());
        agents.activate(request, SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PostMapping("/agent/status")
    public AjaxResult agentStatus(@Valid @RequestBody LegacyRuntimeAgentRequests.Status request) {
        requireOwnedAgent(request.getId());
        agents.status(request, SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    private void requireOwnedSkill(Long id) {
        RightHandSkill skill = skills
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(RightHandSkill::getOwnerType, RightHandSkill::getOwnerUserId)
                        .eq(RightHandSkill::getId, id)
                        .eq(RightHandSkill::getDelFlag, "0")
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (skill == null
                || !"USER".equals(skill.getOwnerType())
                || !Objects.equals(skill.getOwnerUserId(), SecurityUtils.getUserId()))
            throw new ServiceException(Messages.get("error.consumer.runtime.runtime_creator_controller.4"));
    }

    private RightHandRuntimeAgent requireOwnedAgent(Long id) {
        RightHandRuntimeAgent agent = agents.requireAgent(id);
        if (!"USER".equals(agent.getOwnerType()) || !Objects.equals(agent.getOwnerUserId(), SecurityUtils.getUserId()))
            throw new ServiceException(Messages.get("error.consumer.runtime.runtime_creator_controller.5"));
        return agent;
    }
}
