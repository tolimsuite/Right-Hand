package cn.tolim.righthand.application.core.project.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.page.SafePageUtils;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.enums.AspectRatioEnum;
import cn.tolim.righthand.application.core.enums.AuditActionEnum;
import cn.tolim.righthand.application.core.enums.AuditTargetTypeEnum;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.GenModeEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.enums.ScriptTypeEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAuditRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAuditRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
import cn.tolim.righthand.application.core.project.dto.UserProjectCreateRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectPublishRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectQueryRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectUpdateRequest;
import cn.tolim.righthand.application.core.project.service.IUserProjectBusinessService;
import cn.tolim.righthand.application.core.project.service.ProjectStyleSnapshotService;
import cn.tolim.righthand.application.core.project.service.ProjectStyleSnapshotService.ResolvedProjectStyle;
import cn.tolim.righthand.application.core.project.vo.UserProjectVO;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class UserProjectBusinessServiceImpl implements IUserProjectBusinessService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String IS_PUBLIC_YES = "1";

    private static final String IS_PUBLIC_NO = "0";

    private static final Long MOVIE_EPISODE_ID = 0L;

    private static final String CREATION_MODE_GROUP_ADVANCED = "advanced";

    private static final String ASSET_TYPE_STYLE = "style";

    private static final String TASK_TYPE_ASSET_EXTRACT = "asset_extract";

    private static final List<String> ACTIVE_EXTRACT_STATUSES =
            List.of("PENDING", "QUEUED", "PROCESSING", "FINALIZING", "RECOVERING");

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private IRightHandComicAuditRecordService rightHandComicAuditRecordService;

    @Autowired
    private IProjectGenConfigService projectGenConfigService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private cn.tolim.righthand.application.core.project.service.IProjectCascadeDeleteService
            projectCascadeDeleteService;

    @Autowired
    private IRightHandUserComicAssetService rightHandUserComicAssetService;

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private ProjectStyleSnapshotService projectStyleSnapshotService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private cn.tolim.righthand.application.core.project.service.IProjectContentGuardService projectContentGuardService;

    @Autowired
    private cn.tolim.righthand.application.core.publish.service.IPublishPermissionService publishPermissionService;

    @Override
    public List<RightHandComicProject> selectUserProjectList(UserProjectQueryRequest request, Long userId) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicProject::getId,
                RightHandComicProject::getUserId,
                RightHandComicProject::getProjectName,
                RightHandComicProject::getProjectDesc,
                RightHandComicProject::getPendingProjectName,
                RightHandComicProject::getPendingProjectDesc,
                RightHandComicProject::getProjectType,
                RightHandComicProject::getCoverUrl,
                RightHandComicProject::getPendingCoverUrl,
                RightHandComicProject::getAspectRatio,
                RightHandComicProject::getScriptType,
                RightHandComicProject::getVideoStyleType,
                RightHandComicProject::getVideoStyleValue,
                RightHandComicProject::getStyleSource,
                RightHandComicProject::getStyleAssetId,
                RightHandComicProject::getDefaultGenMode,
                RightHandComicProject::getDefaultCreationMode,
                RightHandComicProject::getCurrentStep,
                RightHandComicProject::getStatus,
                RightHandComicProject::getStatusReason,
                RightHandComicProject::getIsPublic,
                RightHandComicProject::getPublishTime,
                RightHandComicProject::getAllowPreview,
                RightHandComicProject::getAllowCopy,
                RightHandComicProject::getPublishedSnapshotId,
                RightHandComicProject::getSourceProjectId,
                RightHandComicProject::getSourceSnapshotId,
                RightHandComicProject::getCopyLabel,
                RightHandComicProject::getCopyCount,
                RightHandComicProject::getCreateTime,
                RightHandComicProject::getUpdateTime);
        wrapper.eq(RightHandComicProject::getUserId, userId);
        wrapper.eq(RightHandComicProject::getDelFlag, "0");
        if (StringUtils.isNotEmpty(request.getProjectName())) {
            wrapper.like(RightHandComicProject::getProjectName, request.getProjectName());
        }
        if (StringUtils.isNotEmpty(request.getProjectType())) {
            wrapper.eq(RightHandComicProject::getProjectType, request.getProjectType());
        }
        if (request.getStatus() != null) {
            wrapper.eq(RightHandComicProject::getStatus, request.getStatus());
        }
        wrapper.orderByDesc(RightHandComicProject::getCreateTime);
        if (Objects.nonNull(request.getPageNum()) || Objects.nonNull(request.getPageSize())) {
            SafePageUtils.startClampedPage(request.getPageNum(), request.getPageSize());
        }
        return rightHandComicProjectService.list(wrapper);
    }

    @Override
    public RightHandComicProject selectUserProjectById(Long id, Long userId) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicProject::getId,
                RightHandComicProject::getUserId,
                RightHandComicProject::getProjectName,
                RightHandComicProject::getProjectDesc,
                RightHandComicProject::getPendingProjectName,
                RightHandComicProject::getPendingProjectDesc,
                RightHandComicProject::getProjectType,
                RightHandComicProject::getCoverUrl,
                RightHandComicProject::getPendingCoverUrl,
                RightHandComicProject::getAspectRatio,
                RightHandComicProject::getScriptType,
                RightHandComicProject::getVideoStyleType,
                RightHandComicProject::getVideoStyleValue,
                RightHandComicProject::getStyleSource,
                RightHandComicProject::getStyleAssetId,
                RightHandComicProject::getDefaultGenMode,
                RightHandComicProject::getDefaultCreationMode,
                RightHandComicProject::getCurrentStep,
                RightHandComicProject::getStatus,
                RightHandComicProject::getStatusReason,
                RightHandComicProject::getIsPublic,
                RightHandComicProject::getPublishTime,
                RightHandComicProject::getAllowPreview,
                RightHandComicProject::getAllowCopy,
                RightHandComicProject::getPublishedSnapshotId,
                RightHandComicProject::getSourceProjectId,
                RightHandComicProject::getSourceSnapshotId,
                RightHandComicProject::getCopyLabel,
                RightHandComicProject::getCopyCount,
                RightHandComicProject::getCreateTime,
                RightHandComicProject::getUpdateTime);
        wrapper.eq(RightHandComicProject::getId, id);
        wrapper.eq(RightHandComicProject::getUserId, userId);
        wrapper.eq(RightHandComicProject::getDelFlag, "0");
        return rightHandComicProjectService.getOne(wrapper);
    }

    private RightHandComicProject selectUserProjectByIdForUpdate(Long id, Long userId) {
        return rightHandComicProjectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, id)
                        .eq(RightHandComicProject::getUserId, userId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private void validateEnumFields(
            String projectType,
            String aspectRatio,
            String scriptType,
            String defaultGenMode,
            String defaultCreationMode) {
        if (StringUtils.isNotEmpty(projectType) && ProjectTypeEnum.getByValue(projectType) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.1"));
        }
        if (StringUtils.isNotEmpty(aspectRatio) && AspectRatioEnum.getByValue(aspectRatio) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.2"));
        }
        if (StringUtils.isNotEmpty(scriptType) && ScriptTypeEnum.getByValue(scriptType) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.3"));
        }
        if (StringUtils.isNotEmpty(defaultGenMode) && GenModeEnum.getByValue(defaultGenMode) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.1"));
        }
        if (StringUtils.isNotEmpty(defaultCreationMode) && CreationModeEnum.getByValue(defaultCreationMode) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.2"));
        }
    }

    private void validateScriptTypeCreationModeCompat(String scriptType, String creationMode) {
        if (StrUtil.isBlank(scriptType) || StrUtil.isBlank(creationMode)) {
            return;
        }
        CreationModeEnum mode = CreationModeEnum.getByValue(creationMode);
        if (Objects.nonNull(mode)
                && CREATION_MODE_GROUP_ADVANCED.equals(mode.getGroup())
                && ScriptTypeEnum.MONOLOGUE.getValue().equals(scriptType)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.1",
                    scriptType,
                    creationMode));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.4"));
        }
    }

    private void assertCoverNotStyleAsset(String coverUrl, Long userId) {
        if (StrUtil.isBlank(coverUrl)) {
            return;
        }
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(coverUrl.trim());
        String relative = mediaUrlResolver.toRelativePath(coverUrl);
        if (StrUtil.isNotBlank(relative)) {
            candidates.add(relative.trim());
        }
        String full = mediaUrlResolver.toFullUrl(coverUrl);
        if (StrUtil.isNotBlank(full)) {
            candidates.add(full.trim());
        }
        LambdaQueryWrapper<RightHandUserComicAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandUserComicAsset::getUserId, userId);
        wrapper.eq(RightHandUserComicAsset::getAssetType, ASSET_TYPE_STYLE);
        wrapper.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandUserComicAsset::getImageUrl, candidates);
        if (rightHandUserComicAssetService.count(wrapper) > 0) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.2",
                    userId,
                    coverUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.5"));
        }
    }

    @Override
    public RightHandComicProject insertUserProject(UserProjectCreateRequest request, Long userId) {
        validateEnumFields(
                request.getProjectType(),
                request.getAspectRatio(),
                request.getScriptType(),
                request.getDefaultGenMode(),
                request.getDefaultCreationMode());

        validateScriptTypeCreationModeCompat(request.getScriptType(), request.getDefaultCreationMode());

        assertCoverNotStyleAsset(request.getCoverUrl(), userId);

        boolean isMovie = ProjectTypeEnum.MOVIE.getValue().equals(request.getProjectType());
        if (isMovie) {
            if (StringUtils.isEmpty(request.getAspectRatio())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.project.service.impl.user_project_business_service_impl.6"));
            }
            if (StringUtils.isEmpty(request.getScriptType())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.project.service.impl.user_project_business_service_impl.7"));
            }
        }

        ResolvedProjectStyle resolvedStyle = null;
        boolean hasStyleSelector =
                StrUtil.isNotBlank(request.getStyleSource()) || Objects.nonNull(request.getStyleAssetId());
        if (hasStyleSelector) {
            resolvedStyle =
                    projectStyleSnapshotService.resolve(request.getStyleSource(), request.getStyleAssetId(), userId);
        }
        String styleName = Objects.nonNull(resolvedStyle) ? resolvedStyle.styleName() : request.getVideoStyleType();
        String stylePrompt =
                Objects.nonNull(resolvedStyle) ? resolvedStyle.publicPrompt() : request.getVideoStyleValue();

        if (StrUtil.isBlank(styleName) || StrUtil.isBlank(stylePrompt)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.3",
                    userId,
                    styleName,
                    stylePrompt));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.project_style_snapshot_service.1"));
        }

        RightHandComicProject project = new RightHandComicProject();
        project.setUserId(userId);
        project.setProjectName(request.getProjectName());
        project.setProjectDesc(request.getProjectDesc());
        project.setProjectType(request.getProjectType());
        project.setCoverUrl(request.getCoverUrl());
        project.setAspectRatio(request.getAspectRatio());
        project.setScriptType(request.getScriptType());
        project.setVideoStyleType(styleName);
        project.setVideoStyleValue(stylePrompt);
        project.setStyleSource(
                Objects.nonNull(resolvedStyle) ? request.getStyleSource().trim().toLowerCase(Locale.ROOT) : null);
        project.setStyleAssetId(Objects.nonNull(resolvedStyle) ? request.getStyleAssetId() : null);
        project.setHiddenStylePromptJson(Objects.nonNull(resolvedStyle) ? resolvedStyle.hiddenPromptJson() : null);
        project.setDefaultGenMode(request.getDefaultGenMode());
        project.setDefaultCreationMode(request.getDefaultCreationMode());
        project.setCurrentStep(isMovie ? 1 : -1);
        project.setStatus(0);
        project.setIsPublic("0");
        project.setAllowPreview(IS_PUBLIC_NO);
        project.setAllowCopy(IS_PUBLIC_NO);
        project.setCopyCount(0L);
        project.setDelFlag("0");
        project.setCreateTime(DateUtils.getNowDate());
        project.setCreateBy(String.valueOf(userId));
        rightHandComicProjectService.save(project);
        return project;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicProject updateUserProject(UserProjectUpdateRequest request, Long userId) {
        RightHandComicProject project = this.selectUserProjectByIdForUpdate(request.getId(), userId);
        if (project == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.8"));
        }
        if (Objects.equals(project.getStatus(), ProjectStatusEnum.AUDITING.getValue())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.4", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.16"));
        }
        boolean styleSelectorTouched = request.getStyleSource() != null || request.getStyleAssetId() != null;
        boolean legacyStyleTouched = request.getVideoStyleType() != null || request.getVideoStyleValue() != null;
        ResolvedProjectStyle resolvedStyle = null;
        String candidateStyleName = null;
        String candidateStylePrompt = null;
        String candidateStyleSource = null;
        Long candidateStyleAssetId = null;
        if (styleSelectorTouched) {
            if (StrUtil.isBlank(request.getStyleSource()) || Objects.isNull(request.getStyleAssetId())) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.5",
                        project.getId(),
                        request.getStyleSource(),
                        request.getStyleAssetId()));
                throw new ServiceException(
                        Messages.get("error.application_core.project.service.project_style_snapshot_service.1"));
            }
            resolvedStyle =
                    projectStyleSnapshotService.resolve(request.getStyleSource(), request.getStyleAssetId(), userId);
            candidateStyleName = resolvedStyle.styleName();
            candidateStylePrompt = resolvedStyle.publicPrompt();
            candidateStyleSource = request.getStyleSource().trim().toLowerCase(Locale.ROOT);
            candidateStyleAssetId = request.getStyleAssetId();
        } else if (legacyStyleTouched) {
            candidateStyleName = request.getVideoStyleType();
            candidateStylePrompt = request.getVideoStyleValue();
            if (StrUtil.isBlank(candidateStyleName) || StrUtil.isBlank(candidateStylePrompt)) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.6",
                        project.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.project.service.project_style_snapshot_service.1"));
            }
        }
        boolean changingStyle = (styleSelectorTouched || legacyStyleTouched)
                && (!Objects.equals(candidateStyleName, project.getVideoStyleType())
                        || !Objects.equals(candidateStylePrompt, project.getVideoStyleValue())
                        || (styleSelectorTouched
                                && (!Objects.equals(candidateStyleSource, project.getStyleSource())
                                        || !Objects.equals(candidateStyleAssetId, project.getStyleAssetId())
                                        || !Objects.equals(
                                                resolvedStyle.hiddenPromptJson(),
                                                project.getHiddenStylePromptJson()))));

        boolean touchingContentFields = request.getAspectRatio() != null
                || request.getScriptType() != null
                || changingStyle
                || request.getDefaultGenMode() != null
                || request.getDefaultCreationMode() != null;
        if (touchingContentFields) {
            projectContentGuardService.assertProjectEditable(project);
        }
        validateEnumFields(
                null,
                request.getAspectRatio(),
                request.getScriptType(),
                request.getDefaultGenMode(),
                request.getDefaultCreationMode());
        boolean changingGenMode = request.getDefaultGenMode() != null
                && !Objects.equals(request.getDefaultGenMode(), project.getDefaultGenMode());
        boolean changingScriptType =
                request.getScriptType() != null && !Objects.equals(request.getScriptType(), project.getScriptType());
        if ((changingGenMode || changingScriptType) && hasAnyStoryboardInProject(project.getId())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.7",
                    project.getId(),
                    changingGenMode,
                    changingScriptType));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.9"));
        }
        Integer beforeStatus = project.getStatus();
        String candidateProjectName = effectiveProjectName(project);
        String candidateProjectDesc = effectiveProjectDesc(project);
        String candidateCoverUrl = effectiveProjectCoverUrl(project);
        boolean metadataTouched = StringUtils.isNotEmpty(request.getProjectName())
                || request.getProjectDesc() != null
                || request.getCoverUrl() != null;
        if (StringUtils.isNotEmpty(request.getProjectName())) {
            candidateProjectName = request.getProjectName().trim();
        }
        if (request.getProjectDesc() != null) {
            candidateProjectDesc = request.getProjectDesc().trim();
        }
        if (request.getCoverUrl() != null) {
            assertCoverNotStyleAsset(request.getCoverUrl(), userId);
            candidateCoverUrl = StrUtil.isBlank(request.getCoverUrl())
                    ? request.getCoverUrl()
                    : mediaUrlResolver.toRelativePath(request.getCoverUrl());
        }
        boolean metadataChanged = (StringUtils.isNotEmpty(request.getProjectName())
                        && !Objects.equals(candidateProjectName, effectiveProjectName(project)))
                || (request.getProjectDesc() != null
                        && !Objects.equals(candidateProjectDesc, effectiveProjectDesc(project)))
                || (request.getCoverUrl() != null
                        && !Objects.equals(candidateCoverUrl, effectiveProjectCoverUrl(project)));
        boolean reviewMetadata = hasApprovedProjectRevision(project) && metadataTouched && metadataChanged;
        boolean submittedForReview =
                reviewMetadata && !Objects.equals(beforeStatus, ProjectStatusEnum.AUDITING.getValue());
        if (reviewMetadata) {
            assertRequiredProjectMetadata(candidateProjectDesc, candidateCoverUrl, project.getId());
            project.setPendingProjectName(candidateProjectName);
            project.setPendingProjectDesc(candidateProjectDesc);
            project.setPendingCoverUrl(candidateCoverUrl);
            project.setStatus(ProjectStatusEnum.AUDITING.getValue());
            project.setStatusReason(null);
        }

        boolean needClearGenConfig = false;
        if (!reviewMetadata && StringUtils.isNotEmpty(request.getProjectName())) {
            project.setProjectName(candidateProjectName);
        }
        if (!reviewMetadata && request.getProjectDesc() != null) {
            project.setProjectDesc(candidateProjectDesc);
        }
        if (!reviewMetadata && request.getCoverUrl() != null) {
            project.setCoverUrl(candidateCoverUrl);
        }
        if (request.getAspectRatio() != null) {
            project.setAspectRatio(request.getAspectRatio());
        }
        if (request.getScriptType() != null) {
            project.setScriptType(request.getScriptType());
        }
        if (changingStyle) {
            assertStyleSwitchAllowed(project.getId());
            project.setVideoStyleType(candidateStyleName);
            project.setVideoStyleValue(candidateStylePrompt);
            project.setStyleSource(candidateStyleSource);
            project.setStyleAssetId(candidateStyleAssetId);
            project.setHiddenStylePromptJson(Objects.nonNull(resolvedStyle) ? resolvedStyle.hiddenPromptJson() : null);
        }
        if (request.getDefaultGenMode() != null) {
            project.setDefaultGenMode(request.getDefaultGenMode());
        }
        if (request.getDefaultCreationMode() != null) {
            String newMode = request.getDefaultCreationMode();
            String oldMode = project.getDefaultCreationMode();
            boolean changingCreationMode = !java.util.Objects.equals(newMode, oldMode);
            if (changingCreationMode && hasAnyStoryboardInProject(project.getId())) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.8",
                        project.getId(),
                        oldMode,
                        newMode));
                throw new ServiceException(Messages.get(
                        "error.application_core.episode.service.impl.user_episode_business_service_impl.5"));
            }
            needClearGenConfig = changingCreationMode && CreationModeEnum.isCrossGroupSwitch(oldMode, newMode);
            project.setDefaultCreationMode(newMode);
        }
        if (Boolean.FALSE.equals(request.getAllowPreview()) && Boolean.TRUE.equals(request.getAllowCopy())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.9", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.10"));
        }
        if (Boolean.FALSE.equals(request.getAllowPreview())) {
            project.setAllowPreview(IS_PUBLIC_NO);
            project.setAllowCopy(IS_PUBLIC_NO);
        } else {
            if (Boolean.TRUE.equals(request.getAllowPreview())) {
                project.setAllowPreview(IS_PUBLIC_YES);
            }
            if (request.getAllowCopy() != null) {
                if (Boolean.TRUE.equals(request.getAllowCopy())
                        && !Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType())) {
                    log.info(Messages.get(
                            "log.application_core.project.service.impl.user_project_business_service_impl.10",
                            project.getId(),
                            project.getProjectType()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.project.service.impl.user_project_business_service_impl.11"));
                }
                boolean previewEnabled = Objects.equals(IS_PUBLIC_YES, project.getAllowPreview());
                if (Boolean.TRUE.equals(request.getAllowCopy()) && !previewEnabled) {
                    log.info(Messages.get(
                            "log.application_core.project.service.impl.user_project_business_service_impl.11",
                            project.getId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.project.service.impl.user_project_business_service_impl.10"));
                }
                project.setAllowCopy(Boolean.TRUE.equals(request.getAllowCopy()) ? IS_PUBLIC_YES : IS_PUBLIC_NO);
            }
        }
        if (!changingStyle) {
            project.setHiddenStylePromptJson(null);
        }
        project.setUpdateTime(DateUtils.getNowDate());
        project.setUpdateBy(String.valueOf(userId));
        validateScriptTypeCreationModeCompat(project.getScriptType(), project.getDefaultCreationMode());
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, project.getId());
        updateWrapper.eq(RightHandComicProject::getUserId, userId);
        updateWrapper.eq(RightHandComicProject::getStatus, beforeStatus);
        if (changingStyle && (Objects.isNull(resolvedStyle) || Objects.isNull(resolvedStyle.hiddenPromptJson()))) {
            updateWrapper.set(RightHandComicProject::getHiddenStylePromptJson, null);
        }
        if (changingStyle && Objects.isNull(resolvedStyle)) {
            updateWrapper.set(RightHandComicProject::getStyleSource, null);
            updateWrapper.set(RightHandComicProject::getStyleAssetId, null);
        }
        if (reviewMetadata) {
            updateWrapper.set(RightHandComicProject::getStatusReason, null);
        }
        boolean updated = rightHandComicProjectService.update(project, updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.12",
                    project.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        if (submittedForReview) {
            rightHandComicAuditRecordService.saveAuditRecord(
                    AuditTargetTypeEnum.PROJECT.getValue(),
                    project.getId(),
                    userId,
                    AuditActionEnum.SUBMIT.getValue(),
                    beforeStatus,
                    ProjectStatusEnum.AUDITING.getValue(),
                    null,
                    String.valueOf(userId));
        }
        if (needClearGenConfig) {
            projectGenConfigService.clearProjectConfig(project.getId(), userId);
        }
        return project;
    }

    private boolean hasAnyStoryboardInProject(Long projectId) {
        if (projectId == null) {
            return false;
        }
        return rightHandStoryboardService.count(
                        Wrappers.<cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard>lambdaQuery()
                                .eq(
                                        cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard
                                                ::getProjectId,
                                        projectId)
                                .eq(
                                        cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard
                                                ::getDelFlag,
                                        "0"))
                > 0;
    }

    private void assertStyleSwitchAllowed(Long projectId) {
        boolean hasAsset = rolePropSceneService
                        .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                                .select(RightHandRolePropScene::getId)
                                .eq(RightHandRolePropScene::getProjectId, projectId)
                                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null)
                != null;
        if (hasAsset) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.13", projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.12"));
        }
        boolean hasActiveTask = extractTaskService
                        .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                .select(RightHandExtractTask::getId)
                                .eq(RightHandExtractTask::getProjectId, projectId)
                                .eq(RightHandExtractTask::getTaskType, TASK_TYPE_ASSET_EXTRACT)
                                .in(RightHandExtractTask::getStatus, ACTIVE_EXTRACT_STATUSES)
                                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null)
                != null;
        if (hasActiveTask) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.14", projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.13"));
        }
    }

    private boolean hasApprovedProjectRevision(RightHandComicProject project) {
        return Objects.equals(project.getStatus(), ProjectStatusEnum.AUDIT_PASSED.getValue())
                || Objects.equals(project.getIsPublic(), IS_PUBLIC_YES)
                || hasPendingProjectMetadata(project);
    }

    private boolean hasPendingProjectMetadata(RightHandComicProject project) {
        return StrUtil.isNotBlank(project.getPendingProjectName())
                || StrUtil.isNotBlank(project.getPendingProjectDesc())
                || StrUtil.isNotBlank(project.getPendingCoverUrl());
    }

    private String effectiveProjectName(RightHandComicProject project) {
        return StrUtil.isNotBlank(project.getPendingProjectName())
                ? project.getPendingProjectName()
                : project.getProjectName();
    }

    private String effectiveProjectDesc(RightHandComicProject project) {
        return StrUtil.isNotBlank(project.getPendingProjectDesc())
                ? project.getPendingProjectDesc()
                : project.getProjectDesc();
    }

    private String effectiveProjectCoverUrl(RightHandComicProject project) {
        return StrUtil.isNotBlank(project.getPendingCoverUrl()) ? project.getPendingCoverUrl() : project.getCoverUrl();
    }

    private void assertRequiredProjectMetadata(String projectDesc, String coverUrl, Long projectId) {
        if (StrUtil.isBlank(projectDesc)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.15", projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.4"));
        }
        if (StrUtil.isBlank(coverUrl)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.16", projectId));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.5"));
        }
        if (!mediaUrlResolver.isSiteImageUrl(coverUrl)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.17",
                    projectId,
                    coverUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int softDeleteUserProjectById(Long id, Long userId) {
        RightHandComicProject project = this.selectUserProjectByIdForUpdate(id, userId);
        if (project == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.8"));
        }
        projectCascadeDeleteService.deleteProjectCascade(id, userId);
        return 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicProject submitAudit(Long id, Long userId) {
        RightHandComicProject project = this.selectUserProjectById(id, userId);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.18", id, userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        Integer beforeStatus = project.getStatus();
        if (Objects.equals(beforeStatus, ProjectStatusEnum.AUDITING.getValue())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.16"));
        }
        if (Objects.equals(beforeStatus, ProjectStatusEnum.AUDIT_PASSED.getValue())
                && !hasPendingExportVideo(project)
                && !hasPendingProjectMetadata(project)
                && Objects.nonNull(project.getPublishedSnapshotId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.6"));
        }
        checkProjectSubmitContent(project);
        assertRequiredProjectMetadata(effectiveProjectDesc(project), effectiveProjectCoverUrl(project), id);
        if (!Objects.equals(IS_PUBLIC_YES, project.getIsPublic())) {
            publishPermissionService.assertCanPublish(userId);
        }
        Integer afterStatus = ProjectStatusEnum.AUDITING.getValue();
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, id);
        updateWrapper.eq(RightHandComicProject::getUserId, userId);
        updateWrapper.eq(RightHandComicProject::getStatus, beforeStatus);
        updateWrapper.set(RightHandComicProject::getStatus, afterStatus);
        updateWrapper.set(RightHandComicProject::getStatusReason, null);
        updateWrapper.set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate());
        boolean updated = rightHandComicProjectService.update(updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.19",
                    id,
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.PROJECT.getValue(),
                id,
                userId,
                AuditActionEnum.SUBMIT.getValue(),
                beforeStatus,
                afterStatus,
                null,
                String.valueOf(userId));
        project.setStatus(afterStatus);
        project.setStatusReason(null);
        return project;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicProject publishProject(UserProjectPublishRequest request, Long userId) {
        Long id = request.getId();
        RightHandComicProject project = this.selectUserProjectById(id, userId);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.20", id, userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(project.getStatus(), ProjectStatusEnum.AUDIT_PASSED.getValue())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.21",
                    id,
                    project.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.14"));
        }
        if (StrUtil.isBlank(request.getProjectDesc())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.22", id));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.4"));
        }
        if (StrUtil.isBlank(request.getCoverUrl())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.23", id));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.5"));
        }
        if (!mediaUrlResolver.isSiteImageUrl(request.getCoverUrl())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.24",
                    id,
                    request.getCoverUrl()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.6"));
        }
        assertCoverNotStyleAsset(request.getCoverUrl(), userId);
        String projectDesc = request.getProjectDesc().trim();
        String coverUrl = mediaUrlResolver.toRelativePath(request.getCoverUrl());
        boolean alreadyPublished = Objects.equals(IS_PUBLIC_YES, project.getIsPublic());
        if (!alreadyPublished) {
            publishPermissionService.assertCanPublish(userId);
        }
        boolean metadataChanged = !Objects.equals(projectDesc, project.getProjectDesc())
                || !Objects.equals(coverUrl, project.getCoverUrl());
        if (metadataChanged) {
            Date now = DateUtils.getNowDate();
            LambdaUpdateWrapper<RightHandComicProject> reviewUpdate = Wrappers.lambdaUpdate();
            reviewUpdate.eq(RightHandComicProject::getId, id);
            reviewUpdate.eq(RightHandComicProject::getUserId, userId);
            reviewUpdate.eq(RightHandComicProject::getStatus, ProjectStatusEnum.AUDIT_PASSED.getValue());
            reviewUpdate.set(RightHandComicProject::getPendingProjectName, effectiveProjectName(project));
            reviewUpdate.set(RightHandComicProject::getPendingProjectDesc, projectDesc);
            reviewUpdate.set(RightHandComicProject::getPendingCoverUrl, coverUrl);
            reviewUpdate.set(RightHandComicProject::getStatus, ProjectStatusEnum.AUDITING.getValue());
            reviewUpdate.set(RightHandComicProject::getStatusReason, null);
            reviewUpdate.set(RightHandComicProject::getUpdateTime, now);
            reviewUpdate.set(RightHandComicProject::getUpdateBy, String.valueOf(userId));
            boolean updated = rightHandComicProjectService.update(reviewUpdate);
            if (!updated) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.25", id));
                throw new ServiceException(
                        Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
            }
            rightHandComicAuditRecordService.saveAuditRecord(
                    AuditTargetTypeEnum.PROJECT.getValue(),
                    id,
                    userId,
                    AuditActionEnum.SUBMIT.getValue(),
                    ProjectStatusEnum.AUDIT_PASSED.getValue(),
                    ProjectStatusEnum.AUDITING.getValue(),
                    null,
                    String.valueOf(userId));
            project.setPendingProjectName(effectiveProjectName(project));
            project.setPendingProjectDesc(projectDesc);
            project.setPendingCoverUrl(coverUrl);
            project.setStatus(ProjectStatusEnum.AUDITING.getValue());
            project.setStatusReason(null);
            project.setUpdateTime(now);
            return project;
        }

        Date now = DateUtils.getNowDate();
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, id);
        updateWrapper.eq(RightHandComicProject::getUserId, userId);
        updateWrapper.set(RightHandComicProject::getProjectDesc, projectDesc);
        updateWrapper.set(RightHandComicProject::getCoverUrl, coverUrl);
        if (!alreadyPublished) {
            updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_YES);
            updateWrapper.set(RightHandComicProject::getPublishTime, now);
        }
        updateWrapper.set(RightHandComicProject::getUpdateTime, now);
        updateWrapper.set(RightHandComicProject::getUpdateBy, String.valueOf(userId));
        rightHandComicProjectService.update(updateWrapper);
        project.setIsPublic(IS_PUBLIC_YES);
        project.setProjectDesc(projectDesc);
        project.setCoverUrl(coverUrl);
        project.setUpdateTime(now);
        if (!alreadyPublished) {
            project.setPublishTime(now);
        }
        return project;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicProject unpublishProject(Long id, Long userId) {
        RightHandComicProject project = this.selectUserProjectById(id, userId);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.26", id, userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(IS_PUBLIC_YES, project.getIsPublic())) {
            return project;
        }
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, id);
        updateWrapper.eq(RightHandComicProject::getUserId, userId);
        updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_NO);
        updateWrapper.set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate());
        updateWrapper.set(RightHandComicProject::getUpdateBy, String.valueOf(userId));
        rightHandComicProjectService.update(updateWrapper);
        project.setIsPublic(IS_PUBLIC_NO);
        return project;
    }

    private boolean hasPendingExportVideo(RightHandComicProject project) {
        if (!Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType())) {
            return false;
        }
        RightHandEpisodeEditor editor = rightHandEpisodeEditorService
                .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getPendingVideoUrl,
                                RightHandEpisodeEditor::getFinalVideoFingerprint,
                                RightHandEpisodeEditor::getPendingVideoFingerprint)
                        .eq(RightHandEpisodeEditor::getProjectId, project.getId())
                        .eq(RightHandEpisodeEditor::getEpisodeId, MOVIE_EPISODE_ID)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandEpisodeEditor::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.nonNull(editor)
                && StringUtils.isNotEmpty(editor.getPendingVideoUrl())
                && !(StrUtil.isNotBlank(editor.getFinalVideoFingerprint())
                        && Objects.equals(editor.getFinalVideoFingerprint(), editor.getPendingVideoFingerprint()));
    }

    private void checkProjectSubmitContent(RightHandComicProject project) {
        if (Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType())) {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorService
                    .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .eq(RightHandEpisodeEditor::getProjectId, project.getId())
                            .eq(RightHandEpisodeEditor::getEpisodeId, MOVIE_EPISODE_ID)
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByDesc(RightHandEpisodeEditor::getId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(editor)
                    && Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.27",
                        project.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.episode.service.impl.user_episode_business_service_impl.8"));
            }
            if (Objects.isNull(editor) || StringUtils.isEmpty(editor.getFinalVideoUrl())) {
                log.info(Messages.get(
                        "log.application_core.project.service.impl.user_project_business_service_impl.28",
                        project.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.episode.service.impl.user_episode_business_service_impl.7"));
            }
            return;
        }
        if (!hasApprovedEpisodeForProject(project.getId())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.user_project_business_service_impl.29",
                    project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.8"));
        }
    }

    private boolean hasApprovedEpisodeForProject(Long projectId) {
        List<RightHandComicEpisode> episodes =
                rightHandComicEpisodeService.list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId, RightHandComicEpisode::getStatus)
                        .eq(RightHandComicEpisode::getProjectId, projectId)
                        .in(
                                RightHandComicEpisode::getStatus,
                                EpisodeStatusEnum.AUDITING.getValue(),
                                EpisodeStatusEnum.AUDIT_PASSED.getValue())
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(episodes)) {
            return false;
        }
        if (episodes.stream()
                .anyMatch(episode -> Objects.equals(episode.getStatus(), EpisodeStatusEnum.AUDIT_PASSED.getValue()))) {
            return true;
        }
        List<Long> auditingIds =
                episodes.stream().map(RightHandComicEpisode::getId).toList();
        return rightHandComicAuditRecordService.count(Wrappers.<RightHandComicAuditRecord>lambdaQuery()
                        .eq(RightHandComicAuditRecord::getTargetType, AuditTargetTypeEnum.EPISODE.getValue())
                        .in(RightHandComicAuditRecord::getTargetId, auditingIds)
                        .eq(RightHandComicAuditRecord::getAction, AuditActionEnum.PASS.getValue()))
                > 0;
    }

    @Override
    public List<UserProjectVO> convertToVOList(List<RightHandComicProject> projects) {
        List<UserProjectVO> result = new ArrayList<>();
        if (projects == null || projects.isEmpty()) {
            return result;
        }
        Set<Long> movieProjectIds = new LinkedHashSet<>();
        Set<Long> seriesProjectIds = new LinkedHashSet<>();
        for (RightHandComicProject project : projects) {
            if (Objects.equals(ProjectTypeEnum.MOVIE.getValue(), project.getProjectType())) {
                movieProjectIds.add(project.getId());
            } else if (Objects.equals(ProjectTypeEnum.SERIES.getValue(), project.getProjectType())) {
                seriesProjectIds.add(project.getId());
            }
        }
        Long userId = projects.get(0).getUserId();
        Map<Long, RightHandEpisodeEditor> editorMap = new HashMap<>();
        if (!movieProjectIds.isEmpty()) {
            for (RightHandEpisodeEditor editor :
                    rightHandEpisodeEditorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .select(
                                    RightHandEpisodeEditor::getId,
                                    RightHandEpisodeEditor::getProjectId,
                                    RightHandEpisodeEditor::getFinalVideoUrl,
                                    RightHandEpisodeEditor::getPendingVideoUrl,
                                    RightHandEpisodeEditor::getExportStatus)
                            .eq(Objects.nonNull(userId), RightHandEpisodeEditor::getUserId, userId)
                            .in(RightHandEpisodeEditor::getProjectId, movieProjectIds)
                            .eq(RightHandEpisodeEditor::getEpisodeId, MOVIE_EPISODE_ID)
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandEpisodeEditor::getId))) {
                editorMap.put(editor.getProjectId(), editor);
            }
        }
        Map<Long, Long> episodeCountMap = countEpisodesByProjectIds(seriesProjectIds, userId);
        Set<Long> allProjectIds = new LinkedHashSet<>();
        for (RightHandComicProject project : projects) {
            allProjectIds.add(project.getId());
        }
        Set<Long> styleLockedProjectIds = findStyleLockedProjectIds(allProjectIds);
        for (RightHandComicProject project : projects) {
            result.add(buildProjectVO(
                    project,
                    editorMap.get(project.getId()),
                    resolveEpisodeCount(project, episodeCountMap),
                    styleLockedProjectIds.contains(project.getId())));
        }
        return result;
    }

    private Map<Long, Long> countEpisodesByProjectIds(Set<Long> seriesProjectIds, Long userId) {
        Map<Long, Long> episodeCountMap = new HashMap<>();
        if (CollectionUtil.isEmpty(seriesProjectIds)) {
            return episodeCountMap;
        }
        QueryWrapper<RightHandComicEpisode> wrapper = new QueryWrapper<>();
        wrapper.select("project_id AS projectId", "COUNT(*) AS episodeTotal")
                .in("project_id", seriesProjectIds)
                .eq(Objects.nonNull(userId), "user_id", userId)
                .eq("del_flag", DEL_FLAG_NORMAL)
                .groupBy("project_id");
        for (Map<String, Object> row : rightHandComicEpisodeService.listMaps(wrapper)) {
            Object projectId = row.get("projectId");
            Object episodeTotal = row.get("episodeTotal");
            if (Objects.isNull(projectId) || Objects.isNull(episodeTotal)) {
                continue;
            }
            episodeCountMap.put(((Number) projectId).longValue(), ((Number) episodeTotal).longValue());
        }
        return episodeCountMap;
    }

    private Long resolveEpisodeCount(RightHandComicProject project, Map<Long, Long> episodeCountMap) {
        if (!Objects.equals(ProjectTypeEnum.SERIES.getValue(), project.getProjectType())) {
            return null;
        }
        return episodeCountMap.getOrDefault(project.getId(), 0L);
    }

    private Set<Long> findStyleLockedProjectIds(Set<Long> projectIds) {
        Set<Long> lockedIds = new LinkedHashSet<>();
        if (CollectionUtil.isEmpty(projectIds)) {
            return lockedIds;
        }
        LambdaQueryWrapper<RightHandRolePropScene> assetWrapper = Wrappers.lambdaQuery();
        assetWrapper
                .select(RightHandRolePropScene::getProjectId)
                .in(RightHandRolePropScene::getProjectId, projectIds)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                .groupBy(RightHandRolePropScene::getProjectId);
        for (RightHandRolePropScene asset : rolePropSceneService.list(assetWrapper)) {
            lockedIds.add(asset.getProjectId());
        }
        LambdaQueryWrapper<RightHandExtractTask> taskWrapper = Wrappers.lambdaQuery();
        taskWrapper
                .select(RightHandExtractTask::getProjectId)
                .in(RightHandExtractTask::getProjectId, projectIds)
                .eq(RightHandExtractTask::getTaskType, TASK_TYPE_ASSET_EXTRACT)
                .in(RightHandExtractTask::getStatus, ACTIVE_EXTRACT_STATUSES)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .groupBy(RightHandExtractTask::getProjectId);
        for (RightHandExtractTask task : extractTaskService.list(taskWrapper)) {
            lockedIds.add(task.getProjectId());
        }
        return lockedIds;
    }

    @Override
    public UserProjectVO convertToVO(RightHandComicProject project) {
        if (project == null) {
            return null;
        }
        List<UserProjectVO> list = convertToVOList(Collections.singletonList(project));
        return list.isEmpty() ? null : list.get(0);
    }

    private UserProjectVO buildProjectVO(
            RightHandComicProject project, RightHandEpisodeEditor editor, Long episodeCount, boolean styleLocked) {
        UserProjectVO.UserProjectVOBuilder builder = UserProjectVO.builder()
                .id(project.getId())
                .projectName(effectiveProjectName(project))
                .projectDesc(effectiveProjectDesc(project))
                .projectType(project.getProjectType())
                .coverUrl(effectiveProjectCoverUrl(project))
                .aspectRatio(project.getAspectRatio())
                .scriptType(project.getScriptType())
                .videoStyleType(project.getVideoStyleType())
                .videoStyleValue(project.getVideoStyleValue())
                .styleSource(project.getStyleSource())
                .styleAssetId(project.getStyleAssetId())
                .styleLocked(styleLocked)
                .defaultGenMode(project.getDefaultGenMode())
                .defaultCreationMode(project.getDefaultCreationMode())
                .currentStep(project.getCurrentStep())
                .status(project.getStatus())
                .statusReason(project.getStatusReason())
                .isPublic(project.getIsPublic())
                .allowPreview(Objects.equals(IS_PUBLIC_YES, project.getAllowPreview()))
                .allowCopy(Objects.equals(IS_PUBLIC_YES, project.getAllowCopy()))
                .publishedSnapshotId(project.getPublishedSnapshotId())
                .sourceProjectId(project.getSourceProjectId())
                .sourceSnapshotId(project.getSourceSnapshotId())
                .copyLabel(project.getCopyLabel())
                .copyCount(Objects.requireNonNullElse(project.getCopyCount(), 0L))
                .episodeCount(episodeCount)
                .createTime(project.getCreateTime())
                .updateTime(project.getUpdateTime());
        if (editor != null) {
            builder.episodeEditorId(editor.getId())
                    .finalVideoUrl(editor.getFinalVideoUrl())
                    .pendingVideoUrl(editor.getPendingVideoUrl())
                    .exportStatus(editor.getExportStatus());
        }
        return builder.build();
    }
}
