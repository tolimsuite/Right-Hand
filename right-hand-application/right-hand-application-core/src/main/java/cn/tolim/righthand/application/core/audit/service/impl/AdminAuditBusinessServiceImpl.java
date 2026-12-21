package cn.tolim.righthand.application.core.audit.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditActionRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditDetailRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditRecordQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminEpisodeAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminProjectAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.service.IAdminAuditBusinessService;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeListVO;
import cn.tolim.righthand.application.core.audit.vo.AuditMovieDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditProjectDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditRecordVO;
import cn.tolim.righthand.application.core.enums.AuditActionEnum;
import cn.tolim.righthand.application.core.enums.AuditTargetTypeEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAuditRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAuditRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.publish.service.IPublishPermissionService;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.event.ProjectAuditPassedEvent;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.pagehelper.Page;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AdminAuditBusinessServiceImpl implements IAdminAuditBusinessService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final Long MOVIE_EPISODE_ID = 0L;

    private static final String PROJECT_TYPE_MOVIE = "movie";

    private static final String PROJECT_TYPE_SERIES = "series";

    private static final String BIZ_DESC_MOVIE = "电影";

    private static final String BIZ_DESC_SERIES = "剧集";

    private static final String IS_PUBLIC_YES = "1";

    private static final String IS_PUBLIC_NO = "0";

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandComicAuditRecordService rightHandComicAuditRecordService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private ISysUserService sysUserService;

    @Autowired
    private IPublishPermissionService publishPermissionService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    public List<RightHandComicProject> selectAuditProjectList(AdminProjectAuditQueryRequest request) {
        return listProjectsByType(request, PROJECT_TYPE_SERIES);
    }

    @Override
    public List<RightHandComicProject> selectAuditMovieList(AdminProjectAuditQueryRequest request) {
        return listProjectsByType(request, PROJECT_TYPE_MOVIE);
    }

    private List<RightHandComicProject> listProjectsByType(AdminProjectAuditQueryRequest request, String projectType) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandComicProject::getProjectType, projectType);
        Integer status = request.getStatus() != null ? request.getStatus() : ProjectStatusEnum.AUDITING.getValue();
        wrapper.eq(RightHandComicProject::getStatus, status);
        if (StrUtil.isNotBlank(request.getProjectName())) {
            wrapper.like(RightHandComicProject::getProjectName, request.getProjectName());
        }
        if (request.getUserId() != null) {
            wrapper.eq(RightHandComicProject::getUserId, request.getUserId());
        }
        if (Objects.equals(status, ProjectStatusEnum.AUDITING.getValue())) {
            wrapper.orderByAsc(RightHandComicProject::getUpdateTime);
        } else {
            wrapper.orderByDesc(RightHandComicProject::getUpdateTime);
        }
        return rightHandComicProjectService.list(wrapper);
    }

    @Override
    public List<AuditEpisodeListVO> selectAuditEpisodeList(AdminEpisodeAuditQueryRequest request) {
        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        Integer status = request.getStatus() != null ? request.getStatus() : EpisodeStatusEnum.AUDITING.getValue();
        wrapper.eq(RightHandComicEpisode::getStatus, status);
        if (request.getProjectId() != null) {
            wrapper.eq(RightHandComicEpisode::getProjectId, request.getProjectId());
        }
        if (StrUtil.isNotBlank(request.getComicTitle())) {
            wrapper.like(RightHandComicEpisode::getComicTitle, request.getComicTitle());
        }
        if (request.getUserId() != null) {
            wrapper.eq(RightHandComicEpisode::getUserId, request.getUserId());
        }
        if (Objects.equals(status, EpisodeStatusEnum.AUDITING.getValue())) {
            wrapper.orderByAsc(RightHandComicEpisode::getUpdateTime);
        } else {
            wrapper.orderByDesc(RightHandComicEpisode::getUpdateTime);
        }
        List<RightHandComicEpisode> episodes = rightHandComicEpisodeService.list(wrapper);
        Map<Long, String> projectTypeMap = loadProjectTypeMap(
                episodes.stream().map(RightHandComicEpisode::getProjectId).collect(Collectors.toList()));
        List<AuditEpisodeListVO> voList = episodes.stream()
                .map(ep -> {
                    String type = projectTypeMap.get(ep.getProjectId());
                    return AuditEpisodeListVO.builder()
                            .id(ep.getId())
                            .projectId(ep.getProjectId())
                            .projectType(type)
                            .projectTypeDesc(bizDesc(type))
                            .episodeNo(ep.getEpisodeNo())
                            .comicTitle(ep.getComicTitle())
                            .comicCoverUrl(ep.getComicCoverUrl())
                            .userId(ep.getUserId())
                            .status(ep.getStatus())
                            .statusReason(ep.getStatusReason())
                            .createTime(ep.getCreateTime())
                            .updateTime(ep.getUpdateTime())
                            .build();
                })
                .collect(Collectors.toList());
        if (episodes instanceof Page) {
            Page<AuditEpisodeListVO> voPage = new Page<>();
            voPage.setTotal(((Page<?>) episodes).getTotal());
            voPage.addAll(voList);
            return voPage;
        }
        return voList;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditProject(AdminAuditActionRequest request, String operator) {
        boolean pass = Boolean.TRUE.equals(request.getPass());
        String reason = request.getReason();
        if (!pass && StrUtil.isBlank(reason)) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.1", request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.1"));
        }
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, request.getId())
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.2", request.getId()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        Integer beforeStatus = project.getStatus();
        if (!Objects.equals(beforeStatus, ProjectStatusEnum.AUDITING.getValue())) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.3",
                    request.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.2"));
        }
        boolean metadataChanged = hasPendingProjectMetadata(project);
        Integer afterStatus =
                pass ? ProjectStatusEnum.AUDIT_PASSED.getValue() : ProjectStatusEnum.AUDIT_FAILED.getValue();
        if (!pass
                && isReauditOfPassedContent(
                        AuditTargetTypeEnum.PROJECT.getValue(),
                        request.getId(),
                        request.getId(),
                        MOVIE_EPISODE_ID,
                        metadataChanged)) {
            afterStatus = ProjectStatusEnum.AUDIT_PASSED.getValue();
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.4", request.getId()));
        }
        Date now = DateUtils.getNowDate();
        boolean autoPublished = pass && !Objects.equals(IS_PUBLIC_YES, project.getIsPublic());
        if (pass) {
            assertProjectReviewContent(project);
            if (autoPublished) {
                publishPermissionService.assertCanPublish(project.getUserId());
            }
        }
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, request.getId());
        updateWrapper.eq(RightHandComicProject::getStatus, beforeStatus);
        updateWrapper.set(RightHandComicProject::getStatus, afterStatus);
        updateWrapper.set(RightHandComicProject::getStatusReason, reason);
        updateWrapper.set(RightHandComicProject::getUpdateBy, operator);
        updateWrapper.set(RightHandComicProject::getUpdateTime, now);
        if (pass && metadataChanged) {
            updateWrapper.set(RightHandComicProject::getProjectName, effectiveProjectName(project));
            updateWrapper.set(RightHandComicProject::getProjectDesc, effectiveProjectDesc(project));
            updateWrapper.set(RightHandComicProject::getCoverUrl, effectiveProjectCoverUrl(project));
            updateWrapper.set(RightHandComicProject::getPendingProjectName, null);
            updateWrapper.set(RightHandComicProject::getPendingProjectDesc, null);
            updateWrapper.set(RightHandComicProject::getPendingCoverUrl, null);
        }
        if (autoPublished) {
            updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_YES);
            updateWrapper.set(RightHandComicProject::getPublishTime, now);
        } else if (Objects.equals(afterStatus, ProjectStatusEnum.AUDIT_FAILED.getValue())) {
            updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_NO);
        }
        boolean updated = rightHandComicProjectService.update(updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.5",
                    request.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        if (pass && PROJECT_TYPE_MOVIE.equals(project.getProjectType())) {
            promotePendingVideo(request.getId(), MOVIE_EPISODE_ID, operator);
        }
        if (pass) {
            applicationEventPublisher.publishEvent(
                    new ProjectAuditPassedEvent(project.getId(), project.getUserId(), now.toInstant()));
        }
        Integer action = pass ? AuditActionEnum.PASS.getValue() : AuditActionEnum.REJECT.getValue();
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.PROJECT.getValue(),
                request.getId(),
                project.getUserId(),
                action,
                beforeStatus,
                afterStatus,
                reason,
                operator);
        if (autoPublished) {
            rightHandComicAuditRecordService.saveAuditRecord(
                    AuditTargetTypeEnum.PROJECT.getValue(),
                    request.getId(),
                    project.getUserId(),
                    AuditActionEnum.FORCE_ONLINE.getValue(),
                    afterStatus,
                    afterStatus,
                    reason,
                    operator);
        }
    }

    private void assertProjectReviewContent(RightHandComicProject project) {
        if (StrUtil.isBlank(effectiveProjectDesc(project))) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.6", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.4"));
        }
        if (StrUtil.isBlank(effectiveProjectCoverUrl(project))) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.7", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.5"));
        }
        if (!mediaUrlResolver.isSiteImageUrl(effectiveProjectCoverUrl(project))) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.8", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.6"));
        }
        if (PROJECT_TYPE_MOVIE.equals(project.getProjectType())) {
            RightHandEpisodeEditor editor = getEditor(project.getId(), MOVIE_EPISODE_ID);
            if (!hasPlayableVideo(editor)) {
                log.info(Messages.get(
                        "log.application_core.audit.service.impl.admin_audit_business_service_impl.9",
                        project.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.7"));
            }
            return;
        }
        if (!hasApprovedEpisodeForProject(project.getId())) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.10", project.getId()));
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
        if (episodes.isEmpty()) {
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
    @Transactional(rollbackFor = Exception.class)
    public void auditEpisode(AdminAuditActionRequest request, String operator) {
        boolean pass = Boolean.TRUE.equals(request.getPass());
        String reason = request.getReason();
        if (!pass && StrUtil.isBlank(reason)) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.11", request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.1"));
        }
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .eq(RightHandComicEpisode::getId, request.getId())
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL));
        if (episode == null) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.12", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12"));
        }
        Integer beforeStatus = episode.getStatus();
        if (!Objects.equals(beforeStatus, EpisodeStatusEnum.AUDITING.getValue())) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.13",
                    request.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.2"));
        }
        boolean metadataChanged = hasPendingEpisodeMetadata(episode);
        Integer afterStatus =
                pass ? EpisodeStatusEnum.AUDIT_PASSED.getValue() : EpisodeStatusEnum.AUDIT_FAILED.getValue();
        if (!pass
                && isReauditOfPassedContent(
                        AuditTargetTypeEnum.EPISODE.getValue(),
                        request.getId(),
                        episode.getProjectId(),
                        request.getId(),
                        metadataChanged)) {
            afterStatus = EpisodeStatusEnum.AUDIT_PASSED.getValue();
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.14", request.getId()));
        }
        LambdaUpdateWrapper<RightHandComicEpisode> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicEpisode::getId, request.getId());
        updateWrapper.eq(RightHandComicEpisode::getStatus, beforeStatus);
        if (pass) {
            assertEpisodeReviewContent(episode);
        }
        updateWrapper.set(RightHandComicEpisode::getStatus, afterStatus);
        updateWrapper.set(RightHandComicEpisode::getStatusReason, reason);
        updateWrapper.set(RightHandComicEpisode::getUpdateBy, operator);
        updateWrapper.set(RightHandComicEpisode::getUpdateTime, DateUtils.getNowDate());
        if (pass && metadataChanged) {
            updateWrapper.set(RightHandComicEpisode::getComicTitle, effectiveEpisodeTitle(episode));
            updateWrapper.set(RightHandComicEpisode::getComicDesc, effectiveEpisodeDesc(episode));
            updateWrapper.set(RightHandComicEpisode::getComicCoverUrl, effectiveEpisodeCoverUrl(episode));
            updateWrapper.set(RightHandComicEpisode::getPendingComicTitle, null);
            updateWrapper.set(RightHandComicEpisode::getPendingComicDesc, null);
            updateWrapper.set(RightHandComicEpisode::getPendingComicCoverUrl, null);
        }
        boolean updated = rightHandComicEpisodeService.update(updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.15",
                    request.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        if (pass) {
            promotePendingVideo(episode.getProjectId(), request.getId(), operator);
        }
        Integer action = pass ? AuditActionEnum.PASS.getValue() : AuditActionEnum.REJECT.getValue();
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.EPISODE.getValue(),
                request.getId(),
                episode.getUserId(),
                action,
                beforeStatus,
                afterStatus,
                reason,
                operator);
    }

    private boolean isReauditOfPassedContent(
            String targetType, Long targetId, Long projectId, Long episodeId, boolean hasPendingMetadata) {
        try {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorService
                    .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .select(RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getPendingVideoUrl)
                            .eq(RightHandEpisodeEditor::getProjectId, projectId)
                            .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByDesc(RightHandEpisodeEditor::getId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            boolean hasPendingVideo = Objects.nonNull(editor) && StrUtil.isNotBlank(editor.getPendingVideoUrl());
            if (!hasPendingVideo && !hasPendingMetadata) {
                return false;
            }
            long passedCount = rightHandComicAuditRecordService.count(Wrappers.<RightHandComicAuditRecord>lambdaQuery()
                    .eq(RightHandComicAuditRecord::getTargetType, targetType)
                    .eq(RightHandComicAuditRecord::getTargetId, targetId)
                    .eq(RightHandComicAuditRecord::getAction, AuditActionEnum.PASS.getValue()));
            return passedCount > 0;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.audit.service.impl.admin_audit_business_service_impl.16",
                            targetType,
                            targetId),
                    ex);
            return false;
        }
    }

    private void promotePendingVideo(Long projectId, Long episodeId, String operator) {
        try {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorService
                    .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .select(
                                    RightHandEpisodeEditor::getId,
                                    RightHandEpisodeEditor::getFinalVideoUrl,
                                    RightHandEpisodeEditor::getFinalVideoFingerprint,
                                    RightHandEpisodeEditor::getPendingVideoUrl,
                                    RightHandEpisodeEditor::getPendingVideoFingerprint)
                            .eq(RightHandEpisodeEditor::getProjectId, projectId)
                            .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByDesc(RightHandEpisodeEditor::getId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(editor) || StrUtil.isBlank(editor.getPendingVideoUrl())) {
                return;
            }
            String oldVideoUrl = editor.getFinalVideoUrl();
            String newVideoUrl = editor.getPendingVideoUrl();
            LambdaUpdateWrapper<RightHandEpisodeEditor> update = Wrappers.lambdaUpdate();
            update.eq(RightHandEpisodeEditor::getId, editor.getId());
            update.set(RightHandEpisodeEditor::getFinalVideoUrl, newVideoUrl);
            update.set(RightHandEpisodeEditor::getFinalVideoFingerprint, editor.getPendingVideoFingerprint());
            update.set(RightHandEpisodeEditor::getPendingVideoUrl, null);
            update.set(RightHandEpisodeEditor::getPendingVideoFingerprint, null);
            update.set(RightHandEpisodeEditor::getUpdateBy, operator);
            update.set(RightHandEpisodeEditor::getUpdateTime, DateUtils.getNowDate());
            rightHandEpisodeEditorService.update(update);
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.17",
                    editor.getId(),
                    projectId,
                    episodeId));
            if (StrUtil.isNotBlank(oldVideoUrl) && !Objects.equals(oldVideoUrl, newVideoUrl)) {
                long refCount = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .eq(RightHandGenRecord::getFileUrl, oldVideoUrl)
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
                if (refCount > 0) {
                    log.info(Messages.get(
                            "log.application_core.audit.service.impl.admin_audit_business_service_impl.18",
                            oldVideoUrl,
                            refCount));
                } else {
                    mediaOssCleanupService.cleanupFiles(Collections.singletonList(oldVideoUrl));
                    log.info(Messages.get(
                            "log.application_core.audit.service.impl.admin_audit_business_service_impl.19",
                            oldVideoUrl));
                }
            }
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.audit.service.impl.admin_audit_business_service_impl.20",
                            projectId,
                            episodeId),
                    ex);
        }
    }

    @Override
    public List<AuditRecordVO> selectAuditRecordList(AdminAuditRecordQueryRequest request) {
        RightHandComicAuditRecord query = new RightHandComicAuditRecord();
        query.setTargetType(request.getTargetType());
        query.setTargetId(request.getTargetId());
        query.setOwnerUserId(request.getOwnerUserId());
        query.setAction(request.getAction());
        List<RightHandComicAuditRecord> list = rightHandComicAuditRecordService.selectAuditRecordList(query);
        List<Long> projectTargetIds = list.stream()
                .filter(r -> AuditTargetTypeEnum.PROJECT.getValue().equals(r.getTargetType()))
                .map(RightHandComicAuditRecord::getTargetId)
                .collect(Collectors.toList());
        Map<Long, String> projectTypeMap = loadProjectTypeMap(projectTargetIds);
        List<AuditRecordVO> voList =
                list.stream().map(r -> convertToVO(r, projectTypeMap)).collect(Collectors.toList());
        if (list instanceof Page) {
            Page<AuditRecordVO> voPage = new Page<>();
            voPage.setTotal(((Page<?>) list).getTotal());
            voPage.addAll(voList);
            return voPage;
        }
        return voList;
    }

    @Override
    public AuditProjectDetailVO getProjectAuditDetail(AdminAuditDetailRequest request) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, request.getId())
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.21", request.getId()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        boolean metadataChanged = hasPendingProjectMetadata(project);
        return AuditProjectDetailVO.builder()
                .id(project.getId())
                .userId(project.getUserId())
                .authorNickname(loadAuthorNickname(project.getUserId()))
                .projectName(effectiveProjectName(project))
                .publishedProjectName(metadataChanged ? project.getProjectName() : null)
                .projectDesc(effectiveProjectDesc(project))
                .publishedProjectDesc(metadataChanged ? project.getProjectDesc() : null)
                .projectType(project.getProjectType())
                .projectTypeDesc(bizDesc(project.getProjectType()))
                .coverUrl(effectiveProjectCoverUrl(project))
                .publishedCoverUrl(metadataChanged ? project.getCoverUrl() : null)
                .metadataChanged(metadataChanged)
                .aspectRatio(project.getAspectRatio())
                .scriptType(project.getScriptType())
                .videoStyleType(project.getVideoStyleType())
                .videoStyleValue(project.getVideoStyleValue())
                .defaultGenMode(project.getDefaultGenMode())
                .defaultCreationMode(project.getDefaultCreationMode())
                .status(project.getStatus())
                .statusReason(project.getStatusReason())
                .isPublic(project.getIsPublic())
                .publishTime(project.getPublishTime())
                .createTime(project.getCreateTime())
                .updateTime(project.getUpdateTime())
                .build();
    }

    @Override
    public AuditMovieDetailVO getMovieAuditDetail(AdminAuditDetailRequest request) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, request.getId())
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.22", request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.9"));
        }
        boolean metadataChanged = hasPendingProjectMetadata(project);
        RightHandEpisodeEditor editor = getEditor(request.getId(), MOVIE_EPISODE_ID);
        return AuditMovieDetailVO.builder()
                .id(project.getId())
                .userId(project.getUserId())
                .authorNickname(loadAuthorNickname(project.getUserId()))
                .projectName(effectiveProjectName(project))
                .publishedProjectName(metadataChanged ? project.getProjectName() : null)
                .projectDesc(effectiveProjectDesc(project))
                .publishedProjectDesc(metadataChanged ? project.getProjectDesc() : null)
                .projectType(project.getProjectType())
                .projectTypeDesc(bizDesc(project.getProjectType()))
                .coverUrl(effectiveProjectCoverUrl(project))
                .publishedCoverUrl(metadataChanged ? project.getCoverUrl() : null)
                .metadataChanged(metadataChanged)
                .aspectRatio(project.getAspectRatio())
                .scriptType(project.getScriptType())
                .videoStyleType(project.getVideoStyleType())
                .videoStyleValue(project.getVideoStyleValue())
                .defaultGenMode(project.getDefaultGenMode())
                .defaultCreationMode(project.getDefaultCreationMode())
                .status(project.getStatus())
                .statusReason(project.getStatusReason())
                .isPublic(project.getIsPublic())
                .publishTime(project.getPublishTime())
                .finalVideoUrl(editor != null ? editor.getFinalVideoUrl() : null)
                .pendingVideoUrl(editor != null ? editor.getPendingVideoUrl() : null)
                .finalCoverUrl(editor != null ? editor.getCoverUrl() : null)
                .exportStatus(editor != null ? editor.getExportStatus() : null)
                .hasVideo(hasPlayableVideo(editor))
                .createTime(project.getCreateTime())
                .updateTime(project.getUpdateTime())
                .build();
    }

    @Override
    public AuditEpisodeDetailVO getEpisodeAuditDetail(AdminAuditDetailRequest request) {
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .eq(RightHandComicEpisode::getId, request.getId())
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL));
        if (episode == null) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.23", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12"));
        }
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, episode.getProjectId())
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        String projectType = project != null ? project.getProjectType() : null;
        Long editorEpisodeId = PROJECT_TYPE_MOVIE.equals(projectType) ? MOVIE_EPISODE_ID : episode.getId();
        RightHandEpisodeEditor editor = getEditor(episode.getProjectId(), editorEpisodeId);
        boolean metadataChanged = hasPendingEpisodeMetadata(episode);
        return AuditEpisodeDetailVO.builder()
                .id(episode.getId())
                .projectId(episode.getProjectId())
                .projectName(project != null ? project.getProjectName() : null)
                .projectType(projectType)
                .projectTypeDesc(bizDesc(projectType))
                .projectDesc(project != null ? project.getProjectDesc() : null)
                .userId(episode.getUserId())
                .authorNickname(loadAuthorNickname(episode.getUserId()))
                .episodeNo(episode.getEpisodeNo())
                .comicTitle(effectiveEpisodeTitle(episode))
                .publishedComicTitle(metadataChanged ? episode.getComicTitle() : null)
                .comicDesc(effectiveEpisodeDesc(episode))
                .publishedComicDesc(metadataChanged ? episode.getComicDesc() : null)
                .comicCoverUrl(effectiveEpisodeCoverUrl(episode))
                .publishedComicCoverUrl(metadataChanged ? episode.getComicCoverUrl() : null)
                .metadataChanged(metadataChanged)
                .genMode(episode.getGenMode())
                .creationMode(episode.getCreationMode())
                .aspectRatio(project != null ? project.getAspectRatio() : null)
                .scriptType(project != null ? project.getScriptType() : null)
                .videoStyleType(project != null ? project.getVideoStyleType() : null)
                .videoStyleValue(project != null ? project.getVideoStyleValue() : null)
                .status(episode.getStatus())
                .statusReason(episode.getStatusReason())
                .finalVideoUrl(editor != null ? editor.getFinalVideoUrl() : null)
                .pendingVideoUrl(editor != null ? editor.getPendingVideoUrl() : null)
                .finalCoverUrl(editor != null ? editor.getCoverUrl() : null)
                .exportStatus(editor != null ? editor.getExportStatus() : null)
                .hasVideo(hasPlayableVideo(editor))
                .createTime(episode.getCreateTime())
                .updateTime(episode.getUpdateTime())
                .build();
    }

    private RightHandEpisodeEditor getEditor(Long projectId, Long episodeId) {
        return rightHandEpisodeEditorService
                .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .eq(RightHandEpisodeEditor::getProjectId, projectId)
                        .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandEpisodeEditor::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private void assertEpisodeReviewContent(RightHandComicEpisode episode) {
        if (StrUtil.isBlank(effectiveEpisodeDesc(episode))) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.24", episode.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.10"));
        }
        if (StrUtil.isNotBlank(effectiveEpisodeCoverUrl(episode))
                && !mediaUrlResolver.isSiteImageUrl(effectiveEpisodeCoverUrl(episode))) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.25", episode.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.6"));
        }
        RightHandEpisodeEditor editor = getEditor(episode.getProjectId(), episode.getId());
        if (!hasPlayableVideo(editor)) {
            log.info(Messages.get(
                    "log.application_core.audit.service.impl.admin_audit_business_service_impl.26", episode.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.7"));
        }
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

    private Boolean hasPlayableVideo(RightHandEpisodeEditor editor) {
        if (editor == null) {
            return Boolean.FALSE;
        }
        String reviewVideoUrl = StrUtil.isNotBlank(editor.getPendingVideoUrl())
                ? editor.getPendingVideoUrl()
                : editor.getFinalVideoUrl();
        return StrUtil.isNotBlank(reviewVideoUrl) && Objects.equals(editor.getExportStatus(), EXPORT_STATUS_SUCCESS);
    }

    private static final Integer EXPORT_STATUS_SUCCESS = 2;

    private Map<Long, String> loadProjectTypeMap(List<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return new HashMap<>();
        }
        Set<Long> ids = projectIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        List<RightHandComicProject> projects =
                rightHandComicProjectService.list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId, RightHandComicProject::getProjectType)
                        .in(RightHandComicProject::getId, ids));
        Map<Long, String> map = new HashMap<>();
        for (RightHandComicProject p : projects) {
            map.put(p.getId(), p.getProjectType());
        }
        return map;
    }

    private String bizDesc(String projectType) {
        return PROJECT_TYPE_MOVIE.equals(projectType) ? BIZ_DESC_MOVIE : BIZ_DESC_SERIES;
    }

    private String loadAuthorNickname(Long userId) {
        if (Objects.isNull(userId)) {
            return null;
        }
        SysUser user = sysUserService.selectUserById(userId);
        return Objects.isNull(user) ? null : user.getNickName();
    }

    private AuditRecordVO convertToVO(RightHandComicAuditRecord record, Map<Long, String> projectTypeMap) {
        AuditTargetTypeEnum targetTypeEnum = AuditTargetTypeEnum.getByValue(record.getTargetType());
        AuditActionEnum actionEnum = AuditActionEnum.getByValue(record.getAction());
        String bizType;
        String bizTypeDesc;
        if (AuditTargetTypeEnum.PROJECT.getValue().equals(record.getTargetType())) {
            bizType = projectTypeMap.get(record.getTargetId());
            bizTypeDesc = bizDesc(bizType);
        } else {
            bizType = "series";
            bizTypeDesc = BIZ_DESC_SERIES;
        }
        return AuditRecordVO.builder()
                .id(record.getId())
                .targetType(record.getTargetType())
                .targetTypeDesc(targetTypeEnum != null ? targetTypeEnum.getDesc() : null)
                .bizType(bizType)
                .bizTypeDesc(bizTypeDesc)
                .targetId(record.getTargetId())
                .ownerUserId(record.getOwnerUserId())
                .action(record.getAction())
                .actionDesc(actionEnum != null ? actionEnum.getDesc() : null)
                .beforeStatus(record.getBeforeStatus())
                .afterStatus(record.getAfterStatus())
                .auditReason(record.getAuditReason())
                .operator(record.getOperator())
                .createTime(record.getCreateTime())
                .build();
    }
}
