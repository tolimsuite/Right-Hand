package cn.tolim.righthand.application.core.episode.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.page.SafePageUtils;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.enums.AuditActionEnum;
import cn.tolim.righthand.application.core.enums.AuditTargetTypeEnum;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.GenModeEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeCreateRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeQueryRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeUpdateRequest;
import cn.tolim.righthand.application.core.episode.service.IUserEpisodeBusinessService;
import cn.tolim.righthand.application.core.episode.vo.UserEpisodeVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAuditRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class UserEpisodeBusinessServiceImpl implements IUserEpisodeBusinessService {
    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private IRightHandComicAuditRecordService rightHandComicAuditRecordService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IProjectGenConfigService projectGenConfigService;

    @Autowired
    private IRightHandComicScriptService rightHandComicScriptService;

    @Autowired
    private IRightHandScenePlotService rightHandScenePlotService;

    @Autowired
    private IRightHandRoleVoiceBindingService rightHandRoleVoiceBindingService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IGenerationArtifactCleanupService
            generationArtifactCleanupService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private cn.tolim.righthand.application.core.project.service.IProjectContentGuardService projectContentGuardService;

    private RightHandComicProject getAndCheckProject(Long projectId, Long userId) {
        return getAndCheckProject(projectId, userId, false);
    }

    private RightHandComicProject getAndCheckProject(Long projectId, Long userId, boolean forUpdate) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicProject::getId, projectId);
        wrapper.eq(RightHandComicProject::getUserId, userId);
        wrapper.eq(RightHandComicProject::getDelFlag, "0");
        wrapper.last(forUpdate, "FOR UPDATE");
        RightHandComicProject project =
                rightHandComicProjectService.list(wrapper).stream().findFirst().orElse(null);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.1",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        return project;
    }

    private void validateEnumFields(String genMode, String creationMode) {
        if (StringUtils.isNotEmpty(genMode) && GenModeEnum.getByValue(genMode) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.1"));
        }
        if (StringUtils.isNotEmpty(creationMode) && CreationModeEnum.getByValue(creationMode) == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.2"));
        }
    }

    @Override
    public List<RightHandComicEpisode> selectUserEpisodeList(UserEpisodeQueryRequest request, Long userId) {
        getAndCheckProject(request.getProjectId(), userId);

        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicEpisode::getProjectId, request.getProjectId());
        wrapper.eq(RightHandComicEpisode::getUserId, userId);
        wrapper.eq(RightHandComicEpisode::getDelFlag, "0");
        if (StringUtils.isNotEmpty(request.getComicTitle())) {
            wrapper.like(RightHandComicEpisode::getComicTitle, request.getComicTitle());
        }
        if (request.getStatus() != null) {
            wrapper.eq(RightHandComicEpisode::getStatus, request.getStatus());
        }
        wrapper.orderByAsc(RightHandComicEpisode::getEpisodeNo);
        SafePageUtils.startClampedPage();
        return rightHandComicEpisodeService.list(wrapper);
    }

    @Override
    public RightHandComicEpisode selectUserEpisodeById(Long id, Long userId) {
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .eq(RightHandComicEpisode::getId, id)
                        .eq(RightHandComicEpisode::getUserId, userId)
                        .eq(RightHandComicEpisode::getDelFlag, "0"));
        if (episode == null) {
            return null;
        }
        getAndCheckProject(episode.getProjectId(), userId);
        return episode;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicEpisode insertUserEpisode(UserEpisodeCreateRequest request, Long userId) {
        RightHandComicProject project = getAndCheckProject(request.getProjectId(), userId, true);

        projectContentGuardService.assertProjectEditable(project);

        if (ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType())) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.3"));
        }

        validateEnumFields(request.getGenMode(), request.getCreationMode());

        Long maxEpisodeNo = rightHandComicEpisodeService.getObj(
                Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getEpisodeNo)
                        .eq(RightHandComicEpisode::getProjectId, request.getProjectId())
                        .eq(RightHandComicEpisode::getDelFlag, "0")
                        .orderByDesc(RightHandComicEpisode::getEpisodeNo)
                        .last("LIMIT 1"),
                obj -> obj != null ? ((Number) obj).longValue() : 0L);
        if (maxEpisodeNo == null) {
            maxEpisodeNo = 0L;
        }

        RightHandComicEpisode episode = new RightHandComicEpisode();
        episode.setProjectId(request.getProjectId());
        episode.setUserId(userId);
        episode.setEpisodeNo(maxEpisodeNo + 1);
        episode.setComicTitle(request.getComicTitle());
        episode.setComicDesc(request.getComicDesc());
        episode.setComicCoverUrl(request.getComicCoverUrl());
        episode.setGenMode(
                StringUtils.isNotEmpty(request.getGenMode()) ? request.getGenMode() : project.getDefaultGenMode());
        episode.setCreationMode(
                StringUtils.isNotEmpty(request.getCreationMode())
                        ? request.getCreationMode()
                        : project.getDefaultCreationMode());
        episode.setStatus(0);
        episode.setDelFlag("0");
        episode.setCreateBy(String.valueOf(userId));
        episode.setCreateTime(DateUtils.getNowDate());
        rightHandComicEpisodeService.save(episode);
        return episode;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicEpisode updateUserEpisode(UserEpisodeUpdateRequest request, Long userId) {
        RightHandComicEpisode episode = selectUserEpisodeById(request.getId(), userId);
        if (episode == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.4"));
        }
        if (Objects.equals(episode.getStatus(), EpisodeStatusEnum.AUDITING.getValue())) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.2", episode.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.16"));
        }

        RightHandComicProject project = getAndCheckProject(episode.getProjectId(), userId);
        boolean touchingContentFields = request.getGenMode() != null || request.getCreationMode() != null;
        if (touchingContentFields) {
            projectContentGuardService.assertProjectEditable(project);
        }

        validateEnumFields(request.getGenMode(), request.getCreationMode());

        Integer beforeStatus = episode.getStatus();
        String candidateTitle = effectiveEpisodeTitle(episode);
        String candidateDesc = effectiveEpisodeDesc(episode);
        String candidateCoverUrl = effectiveEpisodeCoverUrl(episode);
        boolean metadataTouched = StringUtils.isNotEmpty(request.getComicTitle())
                || request.getComicDesc() != null
                || request.getComicCoverUrl() != null;
        if (StringUtils.isNotEmpty(request.getComicTitle())) {
            candidateTitle = request.getComicTitle().trim();
        }
        if (request.getComicDesc() != null) {
            candidateDesc = request.getComicDesc().trim();
        }
        if (request.getComicCoverUrl() != null) {
            String requestCoverUrl = request.getComicCoverUrl().trim();
            candidateCoverUrl = StrUtil.isBlank(requestCoverUrl)
                    ? requestCoverUrl
                    : mediaUrlResolver.toRelativePath(requestCoverUrl);
        }
        boolean metadataChanged = (StringUtils.isNotEmpty(request.getComicTitle())
                        && !Objects.equals(candidateTitle, effectiveEpisodeTitle(episode)))
                || (request.getComicDesc() != null && !Objects.equals(candidateDesc, effectiveEpisodeDesc(episode)))
                || (request.getComicCoverUrl() != null
                        && !Objects.equals(candidateCoverUrl, effectiveEpisodeCoverUrl(episode)));
        boolean reviewMetadata = hasApprovedEpisodeRevision(episode, project) && metadataTouched && metadataChanged;
        boolean submittedForReview =
                reviewMetadata && !Objects.equals(beforeStatus, EpisodeStatusEnum.AUDITING.getValue());
        if (reviewMetadata) {
            assertEpisodeReviewMetadata(candidateDesc, candidateCoverUrl, episode.getId());
            episode.setPendingComicTitle(candidateTitle);
            episode.setPendingComicDesc(candidateDesc);
            episode.setPendingComicCoverUrl(candidateCoverUrl);
            episode.setStatus(EpisodeStatusEnum.AUDITING.getValue());
            episode.setStatusReason(null);
        }

        boolean needClearGenConfig = false;
        if (!reviewMetadata && StringUtils.isNotEmpty(request.getComicTitle())) {
            episode.setComicTitle(candidateTitle);
        }
        if (!reviewMetadata && request.getComicDesc() != null) {
            episode.setComicDesc(candidateDesc);
        }
        if (!reviewMetadata && request.getComicCoverUrl() != null) {
            episode.setComicCoverUrl(candidateCoverUrl);
        }
        if (request.getGenMode() != null) {
            episode.setGenMode(request.getGenMode());
        }
        if (request.getCreationMode() != null) {
            String newMode = request.getCreationMode();
            String oldMode = episode.getCreationMode();
            boolean changingCreationMode = !java.util.Objects.equals(newMode, oldMode);
            if (changingCreationMode && hasStoryboard(episode.getProjectId(), episode.getId())) {
                log.info(Messages.get(
                        "log.application_core.episode.service.impl.user_episode_business_service_impl.3",
                        episode.getProjectId(),
                        episode.getId(),
                        oldMode,
                        newMode));
                throw new ServiceException(Messages.get(
                        "error.application_core.episode.service.impl.user_episode_business_service_impl.5"));
            }
            needClearGenConfig = changingCreationMode && CreationModeEnum.isCrossGroupSwitch(oldMode, newMode);
            episode.setCreationMode(newMode);
        }
        episode.setUpdateBy(String.valueOf(userId));
        episode.setUpdateTime(DateUtils.getNowDate());
        LambdaUpdateWrapper<RightHandComicEpisode> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicEpisode::getId, episode.getId());
        updateWrapper.eq(RightHandComicEpisode::getUserId, userId);
        updateWrapper.eq(RightHandComicEpisode::getStatus, beforeStatus);
        if (reviewMetadata) {
            updateWrapper.set(RightHandComicEpisode::getStatusReason, null);
        }
        boolean updated = rightHandComicEpisodeService.update(episode, updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.4",
                    episode.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        if (submittedForReview) {
            rightHandComicAuditRecordService.saveAuditRecord(
                    AuditTargetTypeEnum.EPISODE.getValue(),
                    episode.getId(),
                    userId,
                    AuditActionEnum.SUBMIT.getValue(),
                    beforeStatus,
                    EpisodeStatusEnum.AUDITING.getValue(),
                    null,
                    String.valueOf(userId));
        }
        if (needClearGenConfig) {
            projectGenConfigService.clearProjectConfig(episode.getProjectId(), userId);
        }
        return episode;
    }

    private boolean hasApprovedEpisodeRevision(RightHandComicEpisode episode, RightHandComicProject project) {
        return Objects.equals(episode.getStatus(), EpisodeStatusEnum.AUDIT_PASSED.getValue())
                || (Objects.equals(episode.getStatus(), EpisodeStatusEnum.AUDITING.getValue())
                        && Objects.nonNull(project.getPublishTime()))
                || hasPendingEpisodeMetadata(episode);
    }

    private boolean hasPendingEpisodeMetadata(RightHandComicEpisode episode) {
        return StrUtil.isNotBlank(episode.getPendingComicTitle())
                || StrUtil.isNotBlank(episode.getPendingComicDesc())
                || StrUtil.isNotBlank(episode.getPendingComicCoverUrl());
    }

    private String effectiveEpisodeTitle(RightHandComicEpisode episode) {
        return StrUtil.isNotBlank(episode.getPendingComicTitle())
                ? episode.getPendingComicTitle()
                : episode.getComicTitle();
    }

    private String effectiveEpisodeDesc(RightHandComicEpisode episode) {
        return StrUtil.isNotBlank(episode.getPendingComicDesc())
                ? episode.getPendingComicDesc()
                : episode.getComicDesc();
    }

    private String effectiveEpisodeCoverUrl(RightHandComicEpisode episode) {
        return StrUtil.isNotBlank(episode.getPendingComicCoverUrl())
                ? episode.getPendingComicCoverUrl()
                : episode.getComicCoverUrl();
    }

    private void assertEpisodeReviewMetadata(String comicDesc, String coverUrl, Long episodeId) {
        if (StrUtil.isBlank(comicDesc)) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.5", episodeId));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.10"));
        }
        if (StrUtil.isNotBlank(coverUrl) && !mediaUrlResolver.isSiteImageUrl(coverUrl)) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.6",
                    episodeId,
                    coverUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.6"));
        }
    }

    private boolean hasStoryboard(Long projectId, Long episodeId) {
        if (projectId == null || episodeId == null) {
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
                                                ::getEpisodeId,
                                        episodeId)
                                .eq(
                                        cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard
                                                ::getDelFlag,
                                        "0"))
                > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int softDeleteUserEpisodeById(Long id, Long userId) {
        RightHandComicEpisode episode = selectUserEpisodeById(id, userId);
        if (episode == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.4"));
        }
        projectContentGuardService.assertProjectEditable(episode.getProjectId());
        Long projectId = episode.getProjectId();
        java.util.List<String> filesToClean = new java.util.ArrayList<>();
        generationArtifactCleanupService.cleanupByEpisode(projectId, id);
        List<RightHandEpisodeEditor> editors =
                rightHandEpisodeEditorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getCoverUrl)
                        .eq(RightHandEpisodeEditor::getProjectId, projectId)
                        .eq(RightHandEpisodeEditor::getEpisodeId, id));
        if (!editors.isEmpty()) {
            for (RightHandEpisodeEditor editor : editors) {
                filesToClean.add(editor.getFinalVideoUrl());
                filesToClean.add(editor.getCoverUrl());
            }
            rightHandEpisodeEditorService.remove(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                    .eq(RightHandEpisodeEditor::getProjectId, projectId)
                    .eq(RightHandEpisodeEditor::getEpisodeId, id));
        }
        rightHandStoryboardService.remove(Wrappers.<RightHandStoryboard>lambdaQuery()
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, id));
        rightHandComicScriptService.remove(Wrappers.<RightHandComicScript>lambdaQuery()
                .eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getEpisodeId, id));
        rightHandScenePlotService.remove(Wrappers.<RightHandScenePlot>lambdaQuery()
                .eq(RightHandScenePlot::getProjectId, projectId)
                .eq(RightHandScenePlot::getEpisodeId, id));
        rightHandRoleVoiceBindingService.remove(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                .eq(RightHandRoleVoiceBinding::getProjectId, projectId)
                .eq(RightHandRoleVoiceBinding::getEpisodeId, id));
        filesToClean.add(episode.getComicCoverUrl());
        int affected = rightHandComicEpisodeService
                                .getBaseMapper()
                                .delete(Wrappers.<RightHandComicEpisode>lambdaQuery()
                                        .eq(RightHandComicEpisode::getId, id)
                                        .eq(RightHandComicEpisode::getUserId, userId))
                        > 0
                ? 1
                : 0;
        mediaOssCleanupService.cleanupFiles(filesToClean);
        return affected;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicEpisode submitAudit(Long id, Long userId) {
        RightHandComicEpisode episode = selectUserEpisodeById(id, userId);
        if (episode == null) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.7", id, userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12"));
        }
        Integer beforeStatus = episode.getStatus();
        if (Objects.equals(beforeStatus, EpisodeStatusEnum.AUDITING.getValue())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.16"));
        }
        RightHandEpisodeEditor editor = rightHandEpisodeEditorService
                .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .eq(RightHandEpisodeEditor::getProjectId, episode.getProjectId())
                        .eq(RightHandEpisodeEditor::getEpisodeId, id)
                        .eq(RightHandEpisodeEditor::getDelFlag, "0")
                        .orderByDesc(RightHandEpisodeEditor::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.equals(beforeStatus, EpisodeStatusEnum.AUDIT_PASSED.getValue())
                && !hasPendingExportVideo(editor)
                && !hasPendingEpisodeMetadata(episode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.6"));
        }
        if (Objects.isNull(editor) || StringUtils.isEmpty(editor.getFinalVideoUrl())) {
            log.info(
                    Messages.get("log.application_core.episode.service.impl.user_episode_business_service_impl.8", id));
            throw new ServiceException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.7"));
        }
        if (Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
            log.info(
                    Messages.get("log.application_core.episode.service.impl.user_episode_business_service_impl.9", id));
            throw new ServiceException(
                    Messages.get("error.application_core.episode.service.impl.user_episode_business_service_impl.8"));
        }
        assertEpisodeReviewMetadata(effectiveEpisodeDesc(episode), effectiveEpisodeCoverUrl(episode), id);
        Integer afterStatus = EpisodeStatusEnum.AUDITING.getValue();
        LambdaUpdateWrapper<RightHandComicEpisode> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicEpisode::getId, id);
        updateWrapper.eq(RightHandComicEpisode::getUserId, userId);
        updateWrapper.eq(RightHandComicEpisode::getStatus, beforeStatus);
        updateWrapper.set(RightHandComicEpisode::getStatus, afterStatus);
        updateWrapper.set(RightHandComicEpisode::getStatusReason, null);
        updateWrapper.set(RightHandComicEpisode::getUpdateTime, DateUtils.getNowDate());
        boolean updated = rightHandComicEpisodeService.update(updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.episode.service.impl.user_episode_business_service_impl.10",
                    id,
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.EPISODE.getValue(),
                id,
                userId,
                AuditActionEnum.SUBMIT.getValue(),
                beforeStatus,
                afterStatus,
                null,
                String.valueOf(userId));
        episode.setStatus(afterStatus);
        episode.setStatusReason(null);
        return episode;
    }

    private boolean hasPendingExportVideo(RightHandEpisodeEditor editor) {
        return Objects.nonNull(editor)
                && StringUtils.isNotEmpty(editor.getPendingVideoUrl())
                && !(StrUtil.isNotBlank(editor.getFinalVideoFingerprint())
                        && Objects.equals(editor.getFinalVideoFingerprint(), editor.getPendingVideoFingerprint()));
    }

    @Override
    public List<UserEpisodeVO> convertToVOList(List<RightHandComicEpisode> episodes) {
        List<UserEpisodeVO> result = new ArrayList<>();
        if (episodes == null || episodes.isEmpty()) {
            return result;
        }
        Set<Long> projectIds = new LinkedHashSet<>();
        Set<Long> episodeIds = new LinkedHashSet<>();
        for (RightHandComicEpisode episode : episodes) {
            projectIds.add(episode.getProjectId());
            episodeIds.add(episode.getId());
        }
        Map<Long, RightHandComicProject> projectMap = new HashMap<>();
        for (RightHandComicProject project :
                rightHandComicProjectService.list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getId,
                                RightHandComicProject::getAspectRatio,
                                RightHandComicProject::getScriptType,
                                RightHandComicProject::getVideoStyleType,
                                RightHandComicProject::getVideoStyleValue)
                        .in(RightHandComicProject::getId, projectIds)
                        .eq(RightHandComicProject::getDelFlag, "0"))) {
            projectMap.put(project.getId(), project);
        }
        Long userId = episodes.get(0).getUserId();
        Map<String, RightHandEpisodeEditor> editorMap = new HashMap<>();
        for (RightHandEpisodeEditor editor :
                rightHandEpisodeEditorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getProjectId,
                                RightHandEpisodeEditor::getEpisodeId,
                                RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getPendingVideoUrl,
                                RightHandEpisodeEditor::getExportStatus)
                        .eq(Objects.nonNull(userId), RightHandEpisodeEditor::getUserId, userId)
                        .in(RightHandEpisodeEditor::getProjectId, projectIds)
                        .in(RightHandEpisodeEditor::getEpisodeId, episodeIds)
                        .eq(RightHandEpisodeEditor::getDelFlag, "0")
                        .orderByAsc(RightHandEpisodeEditor::getId))) {
            editorMap.put(editor.getProjectId() + "_" + editor.getEpisodeId(), editor);
        }
        for (RightHandComicEpisode episode : episodes) {
            result.add(buildEpisodeVO(
                    episode,
                    projectMap.get(episode.getProjectId()),
                    editorMap.get(episode.getProjectId() + "_" + episode.getId())));
        }
        return result;
    }

    @Override
    public UserEpisodeVO convertToVO(RightHandComicEpisode episode) {
        if (episode == null) {
            return null;
        }
        List<UserEpisodeVO> list = convertToVOList(Collections.singletonList(episode));
        return list.isEmpty() ? null : list.get(0);
    }

    private UserEpisodeVO buildEpisodeVO(
            RightHandComicEpisode episode, RightHandComicProject project, RightHandEpisodeEditor editor) {
        UserEpisodeVO.UserEpisodeVOBuilder builder = UserEpisodeVO.builder()
                .id(episode.getId())
                .projectId(episode.getProjectId())
                .episodeNo(episode.getEpisodeNo())
                .comicTitle(effectiveEpisodeTitle(episode))
                .comicDesc(effectiveEpisodeDesc(episode))
                .comicCoverUrl(effectiveEpisodeCoverUrl(episode))
                .genMode(episode.getGenMode())
                .creationMode(episode.getCreationMode())
                .status(episode.getStatus())
                .statusReason(episode.getStatusReason())
                .createTime(episode.getCreateTime())
                .updateTime(episode.getUpdateTime());
        if (project != null) {
            builder.aspectRatio(project.getAspectRatio())
                    .scriptType(project.getScriptType())
                    .videoStyleType(project.getVideoStyleType())
                    .videoStyleValue(project.getVideoStyleValue());
        }
        if (editor != null) {
            builder.episodeEditorId(editor.getId())
                    .finalVideoUrl(editor.getFinalVideoUrl())
                    .pendingVideoUrl(editor.getPendingVideoUrl())
                    .exportStatus(editor.getExportStatus());
        }
        return builder.build();
    }
}
