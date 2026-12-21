package cn.tolim.righthand.application.core.skill.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroup;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroupMember;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMapper;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMemberMapper;
import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IAdminUploadService;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeReferenceErrors;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRelation;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunTaskLink;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRelationMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunTaskLinkMapper;
import cn.tolim.righthand.application.core.skill.service.ISkillAdminService;
import cn.tolim.righthand.application.core.skill.service.ISkillPackageAdminService;
import cn.tolim.righthand.application.core.skill.service.SkillCoverPolicy;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillPackageResourceLoader;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeCapabilities;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.core.domain.SysConfig;
import cn.tolim.righthand.core.service.ISysConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class SkillAdminServiceImpl implements ISkillAdminService {
    private static final String NORMAL = "0";
    private static final String DELETED = "1";
    private static final String DISABLED = "1";
    private static final Pattern SKILL_CODE = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    private static final String PUBLICATION_CONFIG_KEY = "right-hand.skill.allowUserPublicSkills";

    private final RightHandSkillMapper skillMapper;
    private final RightHandSkillRelationMapper relationMapper;
    private final RightHandSkillRunMapper runMapper;
    private final RightHandSkillRunStepMapper stepMapper;
    private final RightHandSkillRunTaskLinkMapper taskLinkMapper;
    private final RightHandMediaTaskMapper mediaTaskMapper;
    private final SkillModelService skillModelService;
    private final SkillPackageResourceLoader packageResourceLoader;
    private final RightHandBusinessGroupMemberMapper groupMemberMapper;
    private final RightHandBusinessGroupMapper groupMapper;
    private final RightHandRuntimeAgentMapper agentMapper;
    private final RightHandRuntimeAgentSkillRefMapper agentSkillRefs;
    private final RightHandRuntimeRunMapper runtimeRuns;
    private final ISkillPackageAdminService packageAdminService;
    private final ISysConfigService sysConfigService;
    private final IAdminUploadService adminUploadService;
    private final SkillCoverPolicy skillCoverPolicy;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillAdminVO.SkillSummary createSkill(
            SkillAdminRequests.CreateRequest request, Long operatorId, String operatorName, boolean platform) {
        if (!platform) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.1"));
        }
        String skillCode = request.getSkillCode();
        if (skillCode == null || !SKILL_CODE.matcher(skillCode).matches()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.2"));
        }
        RightHandSkill skill = new RightHandSkill();
        skill.setSkillCode(skillCode);
        skill.setName(StrUtil.trim(request.getName()));
        skill.setDescription(StrUtil.trim(request.getDescription()));
        skill.setIconUrl(StrUtil.trim(request.getIconUrl()));
        skill.setOwnerType(platform ? "PLATFORM" : "USER");
        skill.setOwnerUserId(platform ? null : operatorId);
        skill.setVisibility("PRIVATE");
        skill.setCacheToDisk(platform && Boolean.TRUE.equals(request.getCacheToDisk()));
        skill.setInvocationScope(request.getInvocationScope());
        skill.setExecutorType("PROMPT");
        skill.setModelCode("");
        skill.setInputSchemaJson("{}");
        skill.setOutputSchemaJson("{}");
        skill.setSystemPrompt("");
        skill.setDefinitionJson("{\"outputKind\":\"TEXT\"}");
        skill.setReasoningPolicy("DISABLED");
        skill.setDefaultReasoningEnabled(false);
        skill.setShowReasoningDefault(false);
        skill.setReasoningBudgetTokens(0);
        skill.setMaxOutputTokens(8192);
        skill.setContextWindowTokens(128000);
        skill.setSafetyMarginTokens(2048);
        skill.setConfigHash(SecureUtil.sha256("unpublished|" + skill.getSkillCode()));
        skill.setStatus(DISABLED);
        skill.setDelFlag(NORMAL);
        skill.setCreateBy(operator(operatorName, operatorId));
        skill.setCreateTime(new Date());
        skill.setUpdateBy(operator(operatorName, operatorId));
        skill.setUpdateTime(new Date());
        try {
            if (skillMapper.insert(skill) != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.10"));
        } catch (DuplicateKeyException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.11"));
        }
        if (request.getTemplateVersionId() != null) {
            packageAdminService.copyVersionToNewSkill(
                    skill.getId(), request.getTemplateVersionId(), operatorId, operatorName);
        }
        return toSkillSummary(skill);
    }

    @Override
    public SkillAdminVO.PageResult<SkillAdminVO.SkillSummary> pageSkills(SkillAdminRequests.PageRequest request) {
        SkillAdminRequests.PageRequest source =
                Objects.requireNonNullElseGet(request, SkillAdminRequests.PageRequest::new);
        boolean orderByOwnerIndex = source.getIncludeDeleted() != null && StrUtil.isNotBlank(source.getOwnerType());
        Page<RightHandSkill> page = skillMapper.selectPage(
                new Page<>(positive(source.getPageNum(), 1), bounded(source.getPageSize(), 20, 100)),
                new LambdaQueryWrapper<RightHandSkill>()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getName,
                                RightHandSkill::getDescription,
                                RightHandSkill::getCapabilityDescription,
                                RightHandSkill::getIconUrl,
                                RightHandSkill::getOwnerType,
                                RightHandSkill::getOwnerUserId,
                                RightHandSkill::getVisibility,
                                RightHandSkill::getCacheToDisk,
                                RightHandSkill::getModerationReason,
                                RightHandSkill::getModeratedBy,
                                RightHandSkill::getModeratedAt,
                                RightHandSkill::getInvocationScope,
                                RightHandSkill::getCurrentVersionId,
                                RightHandSkill::getStatus,
                                RightHandSkill::getDelFlag,
                                RightHandSkill::getModelCode,
                                RightHandSkill::getReasoningPolicy,
                                RightHandSkill::getUpdateTime)
                        .ne(RightHandSkill::getSkillCode, SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT)
                        .eq(source.getSkillId() != null, RightHandSkill::getId, source.getSkillId())
                        .eq(Boolean.FALSE.equals(source.getIncludeDeleted()), RightHandSkill::getDelFlag, "0")
                        .and(
                                StrUtil.isNotBlank(source.getKeyword()),
                                query -> query.like(RightHandSkill::getName, source.getKeyword())
                                        .or()
                                        .like(RightHandSkill::getSkillCode, source.getKeyword()))
                        .eq(StrUtil.isNotBlank(source.getStatus()), RightHandSkill::getStatus, source.getStatus())
                        .eq(
                                StrUtil.isNotBlank(source.getOwnerType()),
                                RightHandSkill::getOwnerType,
                                source.getOwnerType())
                        .eq(source.getOwnerUserId() != null, RightHandSkill::getOwnerUserId, source.getOwnerUserId())
                        .eq(
                                StrUtil.isNotBlank(source.getVisibility()),
                                RightHandSkill::getVisibility,
                                source.getVisibility())
                        .eq(
                                StrUtil.isNotBlank(source.getInvocationScope()),
                                RightHandSkill::getInvocationScope,
                                source.getInvocationScope())
                        .eq(source.getCacheToDisk() != null, RightHandSkill::getCacheToDisk, source.getCacheToDisk())
                        .orderByDesc(
                                orderByOwnerIndex && source.getOwnerUserId() == null, RightHandSkill::getOwnerUserId)
                        .orderByDesc(
                                orderByOwnerIndex && StrUtil.isBlank(source.getStatus()), RightHandSkill::getStatus)
                        .orderByDesc(
                                orderByOwnerIndex && Boolean.TRUE.equals(source.getIncludeDeleted()),
                                RightHandSkill::getDelFlag)
                        .orderByDesc(RightHandSkill::getId));
        return new SkillAdminVO.PageResult<>(
                page.getTotal(),
                page.getRecords().stream().map(this::toSkillSummary).toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateIdentity(SkillAdminRequests.IdentitySaveRequest request, Long operatorId, String operatorName) {
        updateIdentity(request, operatorId, operatorName, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnedIdentity(
            SkillAdminRequests.IdentitySaveRequest request, Long ownerUserId, String operatorName) {
        updateIdentity(request, ownerUserId, operatorName, ownerUserId);
    }

    private void updateIdentity(
            SkillAdminRequests.IdentitySaveRequest request,
            Long operatorId,
            String operatorName,
            Long requiredOwnerUserId) {
        RightHandSkill skill = requireActiveSkillForUpdate(request.getId());
        if (requiredOwnerUserId != null
                && (!"USER".equals(skill.getOwnerType())
                        || !Objects.equals(skill.getOwnerUserId(), requiredOwnerUserId))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.3"));
        }
        String nextName = StrUtil.trim(request.getName());
        String nextDescription = StrUtil.trim(request.getDescription());
        String nextCapabilityDescription = StrUtil.trim(request.getCapabilityDescription());
        String nextIconUrl = StrUtil.trim(request.getIconUrl());
        String nextVisibility = StrUtil.blankToDefault(request.getVisibility(), skill.getVisibility());
        String nextScope = StrUtil.blankToDefault(request.getInvocationScope(), skill.getInvocationScope());
        String nextStatus = normalizeStatus(request.getStatus());
        validateUserPublicStatusTransition(skill, nextVisibility, nextStatus);
        boolean publicTransition = "PUBLIC".equals(nextVisibility) && !"PUBLIC".equals(skill.getVisibility());
        packageAdminService.assertIdentityScopeCompatible(
                skill.getId(), nextScope, DISABLED.equals(nextStatus) && !publicTransition);
        boolean nextDiskCache = request.getCacheToDisk() == null
                ? ("PLATFORM".equals(skill.getOwnerType()) && Boolean.TRUE.equals(skill.getCacheToDisk()))
                : request.getCacheToDisk();
        boolean coverChanged = !Objects.equals(StrUtil.trim(skill.getIconUrl()), nextIconUrl);
        validateVisibilityChange(skill, nextVisibility, nextDiskCache, nextIconUrl, coverChanged);
        if ("PUBLIC".equals(nextVisibility)) {
            if (skill.getCurrentVersionId() == null) {
                if (NORMAL.equals(nextStatus)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.4"));
                }
            } else if (NORMAL.equals(nextStatus)) {
                packageAdminService.assertCurrentVersionRunnable(skill.getId(), nextVisibility);
            } else if (publicTransition) {
                packageAdminService.assertCurrentVersionPublishable(skill.getId());
            }
        }
        if (NORMAL.equals(skill.getStatus()) && DISABLED.equals(nextStatus)) {
            ensureSkillNotInUse(skill);
        }
        var condition = Wrappers.<RightHandSkill>lambdaUpdate()
                .eq(RightHandSkill::getId, skill.getId())
                .eq(RightHandSkill::getDelFlag, NORMAL)
                .set(RightHandSkill::getName, nextName)
                .set(RightHandSkill::getDescription, nextDescription)
                .set(RightHandSkill::getCapabilityDescription, nextCapabilityDescription)
                .set(RightHandSkill::getIconUrl, nextIconUrl)
                .set(RightHandSkill::getVisibility, nextVisibility)
                .set(RightHandSkill::getInvocationScope, nextScope)
                .set(RightHandSkill::getCacheToDisk, nextDiskCache)
                .set(RightHandSkill::getStatus, nextStatus)
                .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                .set(RightHandSkill::getUpdateTime, new Date());
        if (coverChanged) {
            condition
                    .set(RightHandSkill::getCoverDigest, null)
                    .set(RightHandSkill::getCoverMimeType, null)
                    .set(RightHandSkill::getCoverUploadedBy, null)
                    .set(RightHandSkill::getCoverVerifiedAt, null);
        }
        ensureChanged(skillMapper.update(null, condition));
        packageResourceLoader.refreshAfterCommit(skill.getId(), skill.getCurrentVersionId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(SkillAdminRequests.StatusRequest request, Long operatorId, String operatorName) {
        RightHandSkill skill = requireActiveSkillForUpdate(request.getId());
        String nextStatus = normalizeStatus(request.getStatus());
        validateUserPublicStatusTransition(skill, skill.getVisibility(), nextStatus);
        if (DISABLED.equals(skill.getStatus()) && NORMAL.equals(nextStatus) && "PUBLIC".equals(skill.getVisibility())) {
            if (!skillCoverPolicy.validUploadedCover(skill))
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.5"));
            packageAdminService.assertCurrentVersionRunnable(skill.getId(), skill.getVisibility());
        }
        if (DISABLED.equals(skill.getStatus()) && NORMAL.equals(nextStatus)) {
            packageAdminService.assertIdentityScopeCompatible(skill.getId(), skill.getInvocationScope(), false);
        }
        if (NORMAL.equals(skill.getStatus()) && DISABLED.equals(nextStatus)) {
            ensureSkillNotInUse(skill);
        }
        ensureChanged(skillMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandSkill>()
                        .eq(RightHandSkill::getId, skill.getId())
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .set(RightHandSkill::getStatus, nextStatus)
                        .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                        .set(RightHandSkill::getUpdateTime, new Date())));
        packageResourceLoader.refreshAfterCommit(skill.getId(), skill.getCurrentVersionId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSkill(Long id, Long operatorId, String operatorName) {
        RightHandSkill skill = requireActiveSkillForUpdate(id);
        ensureSkillNotInUse(skill);
        ensureChanged(skillMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandSkill>()
                        .eq(RightHandSkill::getId, skill.getId())
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .set(RightHandSkill::getStatus, DISABLED)
                        .set(RightHandSkill::getDelFlag, DELETED)
                        .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                        .set(RightHandSkill::getUpdateTime, new Date())));
        packageResourceLoader.refreshAfterCommit(skill.getId(), skill.getCurrentVersionId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreSkill(Long id, Long operatorId, String operatorName) {
        RightHandSkill skill = requireSkill(id);
        if (!DELETED.equals(skill.getDelFlag())) {
            throw new ServiceException("Skill is not deleted");
        }
        ensureChanged(skillMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandSkill>()
                        .eq(RightHandSkill::getId, skill.getId())
                        .eq(RightHandSkill::getDelFlag, DELETED)
                        .set(RightHandSkill::getStatus, DISABLED)
                        .set(RightHandSkill::getDelFlag, NORMAL)
                        .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                        .set(RightHandSkill::getUpdateTime, new Date())));
        packageResourceLoader.refreshAfterCommit(skill.getId(), skill.getCurrentVersionId());
    }

    @Override
    public SkillAdminVO.PublicationSettings publicationSettings() {
        SkillAdminVO.PublicationSettings result = new SkillAdminVO.PublicationSettings();
        result.setAllowUserPublicSkills(userPublicSkillsAllowed());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePublicationSettings(
            SkillAdminRequests.PublicationSettingsRequest request, Long operatorId, String operatorName) {
        SysConfig query = new SysConfig();
        query.setConfigKey(PUBLICATION_CONFIG_KEY);
        List<SysConfig> rows = sysConfigService.selectConfigList(query);
        String value = Boolean.TRUE.equals(request.getAllowUserPublicSkills()) ? "true" : "false";
        if (rows.isEmpty()) {
            SysConfig created = new SysConfig();
            created.setConfigName("允许用户公开Skill");
            created.setConfigKey(PUBLICATION_CONFIG_KEY);
            created.setConfigValue(value);
            created.setConfigType("Y");
            created.setCreateBy(operator(operatorName, operatorId));
            created.setCreateTime(new Date());
            if (sysConfigService.insertConfig(created) != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.6"));
        } else {
            SysConfig update = rows.get(0);
            update.setConfigValue(value);
            update.setUpdateBy(operator(operatorName, operatorId));
            update.setUpdateTime(new Date());
            if (sysConfigService.updateConfig(update) != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void moderateUnpublish(
            SkillAdminRequests.ModerateUnpublishRequest request, Long operatorId, String operatorName) {
        RightHandSkill skill = requireActiveSkillForUpdate(request.getId());
        if (!"USER".equals(skill.getOwnerType()) || !"PUBLIC".equals(skill.getVisibility())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.7"));
        }
        Date now = new Date();
        ensureChanged(skillMapper.update(
                null,
                Wrappers.<RightHandSkill>lambdaUpdate()
                        .eq(RightHandSkill::getId, skill.getId())
                        .eq(RightHandSkill::getVisibility, "PUBLIC")
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .set(RightHandSkill::getVisibility, "PRIVATE")
                        .set(RightHandSkill::getCacheToDisk, false)
                        .set(RightHandSkill::getModerationReason, StrUtil.trim(request.getReason()))
                        .set(RightHandSkill::getModeratedBy, operatorId)
                        .set(RightHandSkill::getModeratedAt, now)
                        .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                        .set(RightHandSkill::getUpdateTime, now)));
        packageResourceLoader.refreshAfterCommit(skill.getId(), skill.getCurrentVersionId());
    }

    @Override
    public OssUploadResponse uploadCover(
            Long skillId, MultipartFile file, Long operatorId, String operatorName, boolean platformAdmin) {
        assertCoverUploadOwner(requireSkill(skillId), operatorId, platformAdmin);
        SkillCoverPolicy.UploadEvidence evidence = skillCoverPolicy.inspect(file);
        OssUploadResponse uploaded = adminUploadService.uploadAvatar(file);
        if (uploaded == null || !skillCoverPolicy.validManagedImageUrl(uploaded.getUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.8"));
        }
        try {
            transactionTemplate.executeWithoutResult(status -> {
                RightHandSkill locked = requireActiveSkillForUpdate(skillId);
                assertCoverUploadOwner(locked, operatorId, platformAdmin);
                Date now = new Date();
                ensureChanged(skillMapper.update(
                        null,
                        Wrappers.<RightHandSkill>lambdaUpdate()
                                .eq(RightHandSkill::getId, locked.getId())
                                .eq(RightHandSkill::getDelFlag, NORMAL)
                                .set(RightHandSkill::getIconUrl, uploaded.getUrl())
                                .set(RightHandSkill::getCoverDigest, evidence.digest())
                                .set(RightHandSkill::getCoverMimeType, evidence.mimeType())
                                .set(RightHandSkill::getCoverUploadedBy, operatorId)
                                .set(RightHandSkill::getCoverVerifiedAt, now)
                                .set(RightHandSkill::getUpdateBy, operator(operatorName, operatorId))
                                .set(RightHandSkill::getUpdateTime, now)));
            });
            return uploaded;
        } catch (RuntimeException error) {
            skillCoverPolicy.deleteUploaded(uploaded.getUrl());
            throw error;
        }
    }

    @Override
    public List<SkillAdminVO.TextModelOption> listTextModelOptions() {
        return skillModelService.adminOptions();
    }

    @Override
    public SkillAdminVO.PageResult<SkillAdminVO.RunSummary> pageRuns(SkillAdminRequests.RunPageRequest request) {
        SkillAdminRequests.RunPageRequest source =
                Objects.requireNonNullElseGet(request, SkillAdminRequests.RunPageRequest::new);
        Page<RightHandSkillRun> page = runMapper.selectPage(
                new Page<>(positive(source.getPageNum(), 1), bounded(source.getPageSize(), 20, 100)),
                Wrappers.<RightHandSkillRun>lambdaQuery()
                        .select(
                                RightHandSkillRun::getId,
                                RightHandSkillRun::getUserId,
                                RightHandSkillRun::getSkillId,
                                RightHandSkillRun::getSkillVersionId,
                                RightHandSkillRun::getProjectId,
                                RightHandSkillRun::getEpisodeId,
                                RightHandSkillRun::getSkillConfigHash,
                                RightHandSkillRun::getModelCode,
                                RightHandSkillRun::getInvokeSource,
                                RightHandSkillRun::getClientRequestId,
                                RightHandSkillRun::getGeneration,
                                RightHandSkillRun::getStatus,
                                RightHandSkillRun::getStage,
                                RightHandSkillRun::getActionMode,
                                RightHandSkillRun::getQualityMode,
                                RightHandSkillRun::getStartedAt,
                                RightHandSkillRun::getFinishedAt)
                        .eq(source.getSkillId() != null, RightHandSkillRun::getSkillId, source.getSkillId())
                        .eq(source.getUserId() != null, RightHandSkillRun::getUserId, source.getUserId())
                        .eq(StrUtil.isNotBlank(source.getStatus()), RightHandSkillRun::getStatus, source.getStatus())
                        .isNotNull(RightHandSkillRun::getSkillVersionId)
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .orderByDesc(RightHandSkillRun::getId));
        return new SkillAdminVO.PageResult<>(
                page.getTotal(),
                page.getRecords().stream().map(this::toRunSummary).toList());
    }

    @Override
    public SkillAdminVO.RunItem getRun(Long runId) {
        RightHandSkillRun run = runMapper
                .selectList(Wrappers.<RightHandSkillRun>lambdaQuery()
                        .eq(RightHandSkillRun::getId, runId)
                        .isNotNull(RightHandSkillRun::getSkillVersionId)
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null) {
            throw new ServiceException("Runtime run not found");
        }
        SkillAdminVO.RunItem item = toRunItem(run);
        item.setTasks(loadRunTasks(run.getId()));
        return item;
    }

    private List<SkillAdminVO.RunTaskItem> loadRunTasks(Long runId) {
        List<RightHandSkillRunStep> steps = stepMapper.selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                .eq(RightHandSkillRunStep::getRunId, runId)
                .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkillRunStep::getStepSeq)
                .orderByAsc(RightHandSkillRunStep::getId));
        if (steps.isEmpty()) {
            return List.of();
        }
        List<RightHandSkillRunTaskLink> links =
                taskLinkMapper.selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getRunId, runId)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL));
        Map<Long, RightHandSkillRunTaskLink> linkByStep = links.stream()
                .collect(Collectors.toMap(
                        RightHandSkillRunTaskLink::getStepId, Function.identity(), (left, right) -> left));
        List<Long> taskIds = links.stream()
                .map(RightHandSkillRunTaskLink::getMediaTaskId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandMediaTask> tasks = taskIds.isEmpty()
                ? Collections.emptyMap()
                : mediaTaskMapper
                        .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                                .select(
                                        RightHandMediaTask::getId, RightHandMediaTask::getStatus,
                                        RightHandMediaTask::getBillingStatus, RightHandMediaTask::getActualCost)
                                .in(RightHandMediaTask::getId, taskIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandMediaTask::getId, Function.identity()));
        return steps.stream()
                .map(step -> toRunTask(step, linkByStep.get(step.getId()), tasks))
                .toList();
    }

    private SkillAdminVO.RunTaskItem toRunTask(
            RightHandSkillRunStep step, RightHandSkillRunTaskLink link, Map<Long, RightHandMediaTask> tasks) {
        SkillAdminVO.RunTaskItem item = new SkillAdminVO.RunTaskItem();
        item.setStepId(step.getId());
        item.setStepSeq(step.getStepSeq());
        item.setStepKey(step.getStepKey());
        item.setStepExecutionId(step.getStepExecutionId());
        item.setSkillId(step.getSkillId());
        item.setSkillVersionId(step.getSkillVersionId());
        item.setActionMode(step.getActionMode());
        item.setWorkflowAttempt(step.getWorkflowAttempt());
        item.setOrchestrationStatus(step.getOrchestrationStatus());
        if (link != null) {
            item.setMediaTaskId(link.getMediaTaskId());
            RightHandMediaTask task = tasks.get(link.getMediaTaskId());
            if (task != null) {
                item.setMediaStatus(task.getStatus());
                item.setBillingStatus(task.getBillingStatus());
                item.setActualCost(
                        task.getActualCost() == null
                                ? null
                                : task.getActualCost().toPlainString());
            }
        }
        return item;
    }

    private RightHandSkill requireSkill(Long id) {
        if (id == null || id <= 0) {
            throw new ServiceException("Invalid Skill id");
        }
        RightHandSkill skill = skillMapper.selectById(id);
        if (skill == null || SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT.equals(skill.getSkillCode())) {
            throw new ServiceException("Skill not found");
        }
        return skill;
    }

    private RightHandSkill requireActiveSkillForUpdate(Long id) {
        if (id == null || id <= 0) {
            throw new ServiceException("Invalid Skill id");
        }
        RightHandSkill skill = skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .eq(RightHandSkill::getId, id)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (skill == null || SkillRuntimeCapabilities.RETIRED_SCREENPLAY_CHAT.equals(skill.getSkillCode())) {
            throw new ServiceException("Skill not found");
        }
        if (!NORMAL.equals(skill.getDelFlag())) {
            throw new ServiceException("Skill is deleted");
        }
        return skill;
    }

    private SkillAdminVO.SkillSummary toSkillSummary(RightHandSkill skill) {
        SkillAdminVO.SkillSummary item = new SkillAdminVO.SkillSummary();
        item.setId(skill.getId());
        item.setSkillCode(skill.getSkillCode());
        item.setName(SkillRuntimeCapabilities.displayName(skill.getSkillCode(), skill.getName()));
        item.setDescription(SkillRuntimeCapabilities.displayDescription(skill.getSkillCode(), skill.getDescription()));
        item.setCapabilityDescription(skill.getCapabilityDescription());
        item.setIconUrl(skill.getIconUrl());
        item.setOwnerType(skill.getOwnerType());
        item.setOwnerUserId(skill.getOwnerUserId());
        item.setVisibility(skill.getVisibility());
        item.setCacheToDisk(Boolean.TRUE.equals(skill.getCacheToDisk()));
        item.setModerationReason(skill.getModerationReason());
        item.setModeratedBy(skill.getModeratedBy());
        item.setModeratedAt(skill.getModeratedAt());
        item.setInvocationScope(skill.getInvocationScope());
        item.setCurrentVersionId(skill.getCurrentVersionId());
        item.setStatus(skill.getStatus());
        item.setDelFlag(skill.getDelFlag());
        item.setModelCode(skill.getModelCode());
        item.setReasoningPolicy(skill.getReasoningPolicy());
        item.setUpdateTime(skill.getUpdateTime());
        return item;
    }

    private SkillAdminVO.RunSummary toRunSummary(RightHandSkillRun run) {
        SkillAdminVO.RunSummary item = new SkillAdminVO.RunSummary();
        copyRunSummary(run, item);
        return item;
    }

    private SkillAdminVO.RunItem toRunItem(RightHandSkillRun run) {
        SkillAdminVO.RunItem item = new SkillAdminVO.RunItem();
        copyRunSummary(run, item);
        item.setClientRequestDigest(run.getClientRequestDigest());
        item.setExecutionSnapshotDigest(run.getExecutionSnapshotDigest());
        item.setResolvedConfigDigest(run.getResolvedConfigDigest());
        item.setRootRunId(run.getRootRunId());
        item.setParentRunId(run.getParentRunId());
        item.setInputJson(run.getInputJson());
        item.setOutputJson(run.getOutputJson());
        item.setErrorMessage(run.getErrorMessage());
        return item;
    }

    private void copyRunSummary(RightHandSkillRun run, SkillAdminVO.RunSummary item) {
        item.setId(run.getId());
        item.setUserId(run.getUserId());
        item.setSkillId(run.getSkillId());
        item.setSkillVersionId(run.getSkillVersionId());
        item.setProjectId(run.getProjectId());
        item.setEpisodeId(run.getEpisodeId());
        item.setSkillConfigHash(run.getSkillConfigHash());
        item.setModelCode(run.getModelCode());
        item.setInvokeSource(run.getInvokeSource());
        item.setClientRequestId(run.getClientRequestId());
        item.setGeneration(run.getGeneration());
        item.setStatus(run.getStatus());
        item.setStage(run.getStage());
        item.setActionMode(run.getActionMode());
        item.setQualityMode(run.getQualityMode());
        item.setStartedAt(run.getStartedAt());
        item.setFinishedAt(run.getFinishedAt());
        if (run.getStartedAt() != null && run.getFinishedAt() != null) {
            item.setDurationMillis(Math.max(
                    0L, run.getFinishedAt().getTime() - run.getStartedAt().getTime()));
        }
    }

    private static int positive(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private void ensureSkillNotInUse(RightHandSkill skill) {
        List<DependencyReference> refs = new ArrayList<>();
        List<RightHandBusinessGroupMember> memberships =
                groupMemberMapper.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getMemberType, "SKILL")
                        .eq(RightHandBusinessGroupMember::getMemberId, skill.getId())
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL));
        for (RightHandBusinessGroupMember member : memberships) {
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
        List<RightHandRuntimeRun> active = runtimeRuns.selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                .select(RightHandRuntimeRun::getId, RightHandRuntimeRun::getVersionId)
                .eq(RightHandRuntimeRun::getMemberType, "SKILL")
                .eq(RightHandRuntimeRun::getMemberId, skill.getId())
                .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                .eq(RightHandRuntimeRun::getDelFlag, NORMAL));
        for (RightHandRuntimeRun run : active)
            refs.add(RuntimeReferenceErrors.reference(
                    "ACTIVE_RUN",
                    run.getId(),
                    skill.getSkillCode(),
                    skill.getName(),
                    String.valueOf(run.getVersionId()),
                    "EXECUTION",
                    "right-hand/skill/index"));
        List<RightHandRuntimeAgentSkillRef> agentLinks =
                agentSkillRefs.selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentSkillRef::getSkillId, skill.getId()));
        for (RightHandRuntimeAgentSkillRef link : agentLinks) {
            List<RightHandRuntimeAgent> parents = agentMapper.selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                    .select(
                            RightHandRuntimeAgent::getId, RightHandRuntimeAgent::getAgentCode,
                            RightHandRuntimeAgent::getName, RightHandRuntimeAgent::getCurrentVersionId)
                    .eq(RightHandRuntimeAgent::getCurrentVersionId, link.getAgentVersionId())
                    .eq(RightHandRuntimeAgent::getStatus, NORMAL)
                    .eq(RightHandRuntimeAgent::getDelFlag, NORMAL));
            for (RightHandRuntimeAgent parent : parents)
                refs.add(RuntimeReferenceErrors.reference(
                        "AGENT_VERSION",
                        link.getAgentVersionId(),
                        parent.getAgentCode(),
                        parent.getName(),
                        String.valueOf(link.getAgentVersionId()),
                        "CHILD_SKILL",
                        "right-hand/runtimeAgent/index"));
            long executingParents = runtimeRuns.selectCount(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                    .eq(RightHandRuntimeRun::getMemberType, "AGENT")
                    .eq(RightHandRuntimeRun::getVersionId, link.getAgentVersionId())
                    .in(RightHandRuntimeRun::getStatus, "CREATED", "RUNNING", "WAITING_INPUT")
                    .eq(RightHandRuntimeRun::getDelFlag, NORMAL));
            if (executingParents > 0)
                refs.add(RuntimeReferenceErrors.reference(
                        "ACTIVE_RUN",
                        link.getAgentVersionId(),
                        skill.getSkillCode(),
                        skill.getName(),
                        String.valueOf(link.getAgentVersionId()),
                        "CHILD_SKILL",
                        "right-hand/runtimeAgent/index"));
        }
        List<RightHandSkillRelation> oldLinks = relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                .select(RightHandSkillRelation::getParentVersionId)
                .eq(RightHandSkillRelation::getChildSkillId, skill.getId())
                .eq(RightHandSkillRelation::getDelFlag, NORMAL));
        for (Long parentVersionId : oldLinks.stream()
                .map(RightHandSkillRelation::getParentVersionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList()) {
            long entrypoint = skillMapper.selectCount(Wrappers.<RightHandSkill>lambdaQuery()
                    .eq(RightHandSkill::getCurrentVersionId, parentVersionId)
                    .eq(RightHandSkill::getInvocationScope, "ENTRYPOINT")
                    .eq(RightHandSkill::getStatus, NORMAL)
                    .eq(RightHandSkill::getDelFlag, NORMAL));
            long oldRuns = runMapper.selectCount(Wrappers.<RightHandSkillRun>lambdaQuery()
                    .eq(RightHandSkillRun::getSkillVersionId, parentVersionId)
                    .notIn(RightHandSkillRun::getStatus, "SUCCEEDED", "FAILED", "CANCELED")
                    .eq(RightHandSkillRun::getDelFlag, NORMAL));
            if (entrypoint > 0 || oldRuns > 0)
                refs.add(RuntimeReferenceErrors.reference(
                        "SKILL_VERSION",
                        parentVersionId,
                        skill.getSkillCode(),
                        skill.getName(),
                        String.valueOf(parentVersionId),
                        "CHILD_SKILL",
                        "right-hand/skill/index"));
        }
        RuntimeReferenceErrors.reject(refs, refs.size());
    }

    private static int bounded(Integer value, int fallback, int max) {
        return Math.min(positive(value, fallback), max);
    }

    private static String normalizeStatus(String status) {
        if (!NORMAL.equals(status) && !DISABLED.equals(status)) {
            throw new ServiceException("Invalid Skill status");
        }
        return status;
    }

    private void validateUserPublicStatusTransition(RightHandSkill skill, String nextVisibility, String nextStatus) {
        if (DISABLED.equals(skill.getStatus())
                && NORMAL.equals(nextStatus)
                && "USER".equals(skill.getOwnerType())
                && "PUBLIC".equals(nextVisibility)
                && !userPublicSkillsAllowed()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.9"));
        }
    }

    private void validateVisibilityChange(
            RightHandSkill skill, String visibility, boolean cacheToDisk, String iconUrl, boolean coverChanged) {
        if (!Set.of("PUBLIC", "PRIVATE").contains(visibility)) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.10"));
        }
        if ("USER".equals(skill.getOwnerType())
                && "PUBLIC".equals(visibility)
                && !"PUBLIC".equals(skill.getVisibility())
                && !userPublicSkillsAllowed()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.9"));
        }
        if ("PUBLIC".equals(visibility)
                && (coverChanged
                        || !Objects.equals(iconUrl, skill.getIconUrl())
                        || !skillCoverPolicy.validUploadedCover(skill))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.5"));
        }
        if (cacheToDisk && !"PLATFORM".equals(skill.getOwnerType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.11"));
        }
    }

    private boolean userPublicSkillsAllowed() {
        return Boolean.parseBoolean(
                StrUtil.blankToDefault(sysConfigService.selectConfigByKey(PUBLICATION_CONFIG_KEY), "false"));
    }

    private static void assertCoverUploadOwner(RightHandSkill skill, Long operatorId, boolean platformAdmin) {
        if (!platformAdmin
                && (!"USER".equals(skill.getOwnerType()) || !Objects.equals(skill.getOwnerUserId(), operatorId))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.impl.skill_admin_service_impl.3"));
        }
    }

    private static String operator(String name, Long id) {
        return StrUtil.blankToDefault(StrUtil.trim(name), id == null ? "system" : String.valueOf(id));
    }

    private static void ensureChanged(int changed) {
        if (changed != 1) {
            throw new ServiceException("Skill changed concurrently");
        }
    }
}
