package cn.tolim.righthand.application.core.project.snapshot.service.impl;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProjectGenConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.project.snapshot.domain.RightHandProjectCopyRecord;
import cn.tolim.righthand.application.core.project.snapshot.domain.RightHandProjectPublishSnapshot;
import cn.tolim.righthand.application.core.project.snapshot.domain.RightHandProjectPublishSnapshotMedia;
import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectCopyLabelRequest;
import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectSnapshotRebuildRequest;
import cn.tolim.righthand.application.core.project.snapshot.dto.ProjectSnapshotCopyRequest;
import cn.tolim.righthand.application.core.project.snapshot.mapper.RightHandProjectCopyRecordMapper;
import cn.tolim.righthand.application.core.project.snapshot.mapper.RightHandProjectPublishSnapshotMapper;
import cn.tolim.righthand.application.core.project.snapshot.mapper.RightHandProjectPublishSnapshotMediaMapper;
import cn.tolim.righthand.application.core.project.snapshot.model.ProjectCaseAccessReason;
import cn.tolim.righthand.application.core.project.snapshot.model.ProjectCaseAccessSubject;
import cn.tolim.righthand.application.core.project.snapshot.model.ProjectSnapshotDocument;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectCaseAccessService;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectSnapshotService;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectCaseAccessSummary;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectSnapshotCopyResultVO;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectSnapshotPreviewVO;
import cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceBindingBusinessService;
import cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.event.ProjectAuditPassedEvent;
import cn.tolim.righthand.communal.event.ProjectCascadeDeletingEvent;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectSnapshotServiceImpl implements IProjectSnapshotService {
    private static final int SCHEMA_VERSION = 1;
    private static final int MAX_NODE_COUNT = 10_000;
    private static final int MAX_SNAPSHOT_BYTES = 16 * 1024 * 1024;
    private static final int SNAPSHOT_RETENTION_COUNT = 20;
    private static final int SNAPSHOT_RETENTION_DAYS = 180;
    private static final int PROJECT_STATUS_DRAFT = 0;
    private static final int PROJECT_STATUS_AUDIT_PASSED = 4;
    private static final int PREVIEW_STEP = 7;
    private static final String NORMAL = "0";
    private static final String YES = "1";
    private static final String MOVIE = "movie";
    private static final long MOVIE_EPISODE_ID = 0L;
    private static final int GEN_SUCCESS = 1;
    private static final String AUDIO_SUCCEEDED = "SUCCEEDED";
    private static final String IMAGE_COMPLETED = "completed";
    private static final String DEFAULT_COPY_LABEL = "复制";
    private static final String COPY_LOCK_PREFIX = "right-hand:project:snapshot:copy:";
    private static final String REBUILD_LOCK_PREFIX = "right-hand:project:snapshot:rebuild:";

    private final RightHandProjectPublishSnapshotMapper snapshotMapper;
    private final RightHandProjectPublishSnapshotMediaMapper snapshotMediaMapper;
    private final RightHandProjectCopyRecordMapper copyRecordMapper;
    private final IProjectCaseAccessService projectCaseAccessService;
    private final IRightHandComicProjectService projectService;
    private final IRightHandComicEpisodeService episodeService;
    private final IRightHandComicScriptService scriptService;
    private final IRightHandRolePropSceneService assetService;
    private final IRightHandRolePropSceneFormService formService;
    private final IRightHandRolePropSceneFormImageService formImageService;
    private final IRightHandScenePlotService scenePlotService;
    private final IRightHandStoryboardService storyboardService;
    private final IRightHandGenRecordService genRecordService;
    private final IRightHandAudioRecordService audioRecordService;
    private final IRightHandMediaTaskService mediaTaskService;
    private final IRightHandAudioAssetService audioAssetService;
    private final IRightHandRoleVoiceBindingService voiceBindingService;
    private final IRoleVoiceBindingBusinessService roleVoiceBindingBusinessService;
    private final IRightHandEpisodeEditorService editorService;
    private final RightHandProjectGenConfigMapper projectGenConfigMapper;
    private final MediaUrlResolver mediaUrlResolver;
    private final ProjectSnapshotStageAssembler snapshotStageAssembler;
    private final RedissonClient redissonClient;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void onProjectAuditPassed(ProjectAuditPassedEvent event) {
        captureApprovedSnapshot(event.projectId(), event.ownerUserId(), "audit-snapshot");
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void onProjectCascadeDeleting(ProjectCascadeDeletingEvent event) {
        deleteProjectSnapshotData(event.projectId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void afterProjectCascadeDeleted(ProjectCascadeDeletingEvent event) {
        Set<Long> candidates = new LinkedHashSet<>();
        candidates.add(event.sourceSnapshotId());
        snapshotMapper
                .selectList(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                        .select(RightHandProjectPublishSnapshot::getId)
                        .eq(RightHandProjectPublishSnapshot::getProjectId, event.projectId()))
                .forEach(row -> candidates.add(row.getId()));
        removeUnprotectedSnapshots(candidates, null, event.projectId());
    }

    @Override
    public void captureApprovedSnapshot(Long projectId, Long ownerUserId, String operator) {
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, ownerUserId)
                .eq(RightHandComicProject::getDelFlag, NORMAL));
        if (project == null || !Objects.equals(project.getStatus(), PROJECT_STATUS_AUDIT_PASSED)) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.1",
                    projectId,
                    ownerUserId));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.1"));
        }

        ProjectSnapshotDocument document = loadDocument(project);
        int nodeCount = countNodes(document);
        if (nodeCount > MAX_NODE_COUNT) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.2",
                    projectId,
                    nodeCount));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.2"));
        }
        String snapshotJson = JSON.toJSONString(document);
        if (snapshotJson.getBytes(StandardCharsets.UTF_8).length > MAX_SNAPSHOT_BYTES) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.3",
                    projectId,
                    snapshotJson.length()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.3"));
        }
        String contentHash = sha256(snapshotJson);
        RightHandProjectPublishSnapshot previous = snapshotMapper
                .selectList(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                        .eq(RightHandProjectPublishSnapshot::getProjectId, projectId)
                        .orderByDesc(RightHandProjectPublishSnapshot::getRevisionNo)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);

        RightHandProjectPublishSnapshot snapshot = new RightHandProjectPublishSnapshot();
        snapshot.setProjectId(projectId);
        snapshot.setOwnerUserId(ownerUserId);
        snapshot.setRevisionNo(previous == null ? 1 : previous.getRevisionNo() + 1);
        snapshot.setSchemaVersion(SCHEMA_VERSION);
        snapshot.setContentHash(contentHash);
        snapshot.setSnapshotJson(snapshotJson);
        snapshot.setNodeCount(nodeCount);
        snapshot.setCreateTime(DateUtils.getNowDate());
        snapshot.setCreateBy(operator);
        if (snapshotMapper.insert(snapshot) != 1 || snapshot.getId() == null) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.4", projectId));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.4"));
        }
        saveSnapshotMediaReferences(snapshot.getId(), document);

        boolean switched = projectService.update(Wrappers.<RightHandComicProject>lambdaUpdate()
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, ownerUserId)
                .eq(RightHandComicProject::getStatus, PROJECT_STATUS_AUDIT_PASSED)
                .set(RightHandComicProject::getPublishedSnapshotId, snapshot.getId())
                .set(RightHandComicProject::getUpdateBy, operator)
                .set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate()));
        if (!switched) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.5",
                    projectId,
                    snapshot.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.5"));
        }
        pruneHistoricalSnapshots(projectId, snapshot.getId());
        log.info(Messages.get(
                "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.6",
                projectId,
                snapshot.getId(),
                snapshot.getRevisionNo(),
                nodeCount));
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectSnapshotPreviewVO preview(Long projectId) {
        RightHandComicProject project = requirePublicProject(projectId, false, "FOR SHARE");
        RightHandProjectPublishSnapshot snapshot = requireCurrentSnapshot(project);
        ProjectSnapshotDocument document = parseDocument(snapshot);
        return buildPreview(project, snapshot, document);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectSnapshotCopyResultVO copy(ProjectSnapshotCopyRequest request, Long userId, String operator) {
        RLock lock = redissonClient.getLock(COPY_LOCK_PREFIX + userId + ":" + request.getRequestId());
        boolean locked = false;
        boolean unlockAfterCompletion = false;
        try {
            locked = lock.tryLock(5, TimeUnit.SECONDS);
            if (!locked) {
                log.info(Messages.get(
                        "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.7",
                        request.getId(),
                        userId,
                        request.getRequestId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.6"));
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (lock.isHeldByCurrentThread()) {
                            lock.unlock();
                        }
                    }
                });
                unlockAfterCompletion = true;
            }
            RightHandProjectCopyRecord existing = findCopyRecord(userId, request.getRequestId());
            if (existing != null) {
                return reuseCopyResult(existing, request.getId());
            }
            RightHandComicProject source = requirePublicProject(request.getId(), true, "FOR UPDATE");
            RightHandProjectPublishSnapshot snapshot = requireCurrentSnapshot(source);
            ProjectSnapshotDocument document = parseDocument(snapshot);
            validateMovieDocument(document, source, snapshot);
            Long targetProjectId = copyMovieDocument(document, source, snapshot, request, userId, operator);

            RightHandProjectCopyRecord record = new RightHandProjectCopyRecord();
            record.setUserId(userId);
            record.setRequestId(request.getRequestId());
            record.setSourceProjectId(source.getId());
            record.setSourceSnapshotId(snapshot.getId());
            record.setTargetProjectId(targetProjectId);
            record.setCreateTime(DateUtils.getNowDate());
            ensureCopySaved(copyRecordMapper.insert(record) == 1, "copy-record", source.getId());

            boolean counted = projectService.update(Wrappers.<RightHandComicProject>lambdaUpdate()
                    .eq(RightHandComicProject::getId, source.getId())
                    .setSql("copy_count = COALESCE(copy_count, 0) + 1"));
            ensureCopySaved(counted, "copy-count", source.getId());
            return ProjectSnapshotCopyResultVO.builder()
                    .projectId(targetProjectId)
                    .sourceProjectId(source.getId())
                    .sourceSnapshotId(snapshot.getId())
                    .copyLabel(DEFAULT_COPY_LABEL)
                    .reused(false)
                    .build();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.8",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.7"));
        } finally {
            if (locked && !unlockAfterCompletion && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void updateCopyLabel(AdminProjectCopyLabelRequest request, String operator) {
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(RightHandComicProject::getId, RightHandComicProject::getSourceProjectId)
                .eq(RightHandComicProject::getId, request.getId())
                .eq(RightHandComicProject::getDelFlag, NORMAL));
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.9",
                    request.getId()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (project.getSourceProjectId() == null) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.10",
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.8"));
        }
        String label = StrUtil.blankToDefault(StrUtil.trim(request.getCopyLabel()), DEFAULT_COPY_LABEL);
        boolean updated = projectService.update(Wrappers.<RightHandComicProject>lambdaUpdate()
                .eq(RightHandComicProject::getId, project.getId())
                .set(RightHandComicProject::getCopyLabel, label)
                .set(RightHandComicProject::getUpdateBy, operator)
                .set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate()));
        if (!updated) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.11",
                    project.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.9"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rebuildApprovedSnapshot(AdminProjectSnapshotRebuildRequest request, String operator) {
        RLock lock = redissonClient.getLock(REBUILD_LOCK_PREFIX + request.getId());
        boolean locked = false;
        boolean unlockAfterCompletion = false;
        try {
            locked = lock.tryLock(5, TimeUnit.SECONDS);
            if (!locked) {
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.10"));
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (lock.isHeldByCurrentThread()) {
                            lock.unlock();
                        }
                    }
                });
                unlockAfterCompletion = true;
            }
            RightHandComicProject project = projectService
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .eq(RightHandComicProject::getId, request.getId())
                            .eq(RightHandComicProject::getDelFlag, NORMAL)
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (project == null) {
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
            }
            if (!Objects.equals(project.getStatus(), PROJECT_STATUS_AUDIT_PASSED)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.11"));
            }
            if (!YES.equals(project.getIsPublic())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.12"));
            }
            RightHandProjectPublishSnapshot current = requireCurrentSnapshot(project);
            ProjectSnapshotDocument currentDocument = loadDocument(project);
            ProjectSnapshotDocument approvedDocument = parseDocument(current);
            if (!Objects.equals(approvedContentDigest(approvedDocument), approvedContentDigest(currentDocument))) {
                log.info(Messages.get(
                        "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.12",
                        project.getId(),
                        current.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.13"));
            }
            if (Objects.equals(rebuildDigest(approvedDocument), rebuildDigest(currentDocument))) {
                log.info(Messages.get(
                        "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.13",
                        project.getId(),
                        current.getId()));
                return;
            }
            captureApprovedSnapshot(project.getId(), project.getUserId(), operator);
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.14",
                    project.getId(),
                    operator,
                    StrUtil.trim(request.getReason()).replaceAll("[\\r\\n\\t]+", " ")));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.14"));
        } finally {
            if (locked && !unlockAfterCompletion && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private ProjectSnapshotDocument loadDocument(RightHandComicProject project) {
        Long projectId = project.getId();
        ProjectSnapshotDocument document = new ProjectSnapshotDocument();
        document.setSchemaVersion(SCHEMA_VERSION);
        document.setProject(project);
        document.setEpisodes(episodeService.list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                .eq(RightHandComicEpisode::getProjectId, projectId)
                .eq(RightHandComicEpisode::getDelFlag, NORMAL)
                .orderByAsc(RightHandComicEpisode::getEpisodeNo, RightHandComicEpisode::getId)));
        document.setScripts(scriptService.list(Wrappers.<RightHandComicScript>lambdaQuery()
                .eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getDelFlag, NORMAL)
                .orderByAsc(RightHandComicScript::getEpisodeId, RightHandComicScript::getId)));
        document.setAssets(assetService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getDelFlag, NORMAL)
                .orderByAsc(RightHandRolePropScene::getEpisodeId, RightHandRolePropScene::getId)));
        document.setForms(formService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                .eq(RightHandRolePropSceneForm::getProjectId, projectId)
                .eq(RightHandRolePropSceneForm::getDelFlag, NORMAL)
                .orderByAsc(RightHandRolePropSceneForm::getEpisodeId, RightHandRolePropSceneForm::getId)));
        document.setFormImages(formImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, NORMAL)
                .orderByAsc(
                        RightHandRolePropSceneFormImage::getFormId,
                        RightHandRolePropSceneFormImage::getSortOrder,
                        RightHandRolePropSceneFormImage::getCreateTime,
                        RightHandRolePropSceneFormImage::getId)));
        document.setScenePlots(scenePlotService.list(Wrappers.<RightHandScenePlot>lambdaQuery()
                .eq(RightHandScenePlot::getProjectId, projectId)
                .eq(RightHandScenePlot::getDelFlag, NORMAL)
                .orderByAsc(RightHandScenePlot::getEpisodeId, RightHandScenePlot::getId)));
        document.setStoryboards(storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getDelFlag, NORMAL)
                .orderByAsc(
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getId)));
        document.setGenerationRecords(genRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .eq(RightHandGenRecord::getProjectId, projectId)
                .eq(RightHandGenRecord::getDelFlag, NORMAL)
                .orderByAsc(RightHandGenRecord::getId)));
        document.setAudioRecords(audioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                .eq(RightHandAudioRecord::getProjectId, projectId)
                .eq(RightHandAudioRecord::getDelFlag, NORMAL)
                .orderByAsc(RightHandAudioRecord::getId)));
        freezeLipSyncStatuses(document);
        document.setAudioAssets(audioAssetService.list(Wrappers.<RightHandAudioAsset>lambdaQuery()
                .eq(RightHandAudioAsset::getProjectId, projectId)
                .eq(RightHandAudioAsset::getDelFlag, NORMAL)
                .orderByAsc(RightHandAudioAsset::getId)));
        document.setVoiceBindings(voiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                .eq(RightHandRoleVoiceBinding::getProjectId, projectId)
                .eq(RightHandRoleVoiceBinding::getDelFlag, NORMAL)
                .orderByAsc(RightHandRoleVoiceBinding::getId)));
        List<Long> characterIds = document.getAssets().stream()
                .filter(asset -> "character".equals(asset.getAssetType()))
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .toList();
        if (!characterIds.isEmpty()) {
            Map<Long, RoleVoiceBindingVO> voiceViews =
                    roleVoiceBindingBusinessService.queryByAssetIds(characterIds, project.getUserId());
            document.setVoiceBindingViews(characterIds.stream()
                    .map(voiceViews::get)
                    .filter(Objects::nonNull)
                    .toList());
        }
        document.setGenerationConfigs(
                projectGenConfigMapper.selectList(Wrappers.<RightHandProjectGenConfig>lambdaQuery()
                        .eq(RightHandProjectGenConfig::getProjectId, projectId)
                        .eq(RightHandProjectGenConfig::getDelFlag, NORMAL)
                        .orderByAsc(RightHandProjectGenConfig::getId)));
        List<RightHandEpisodeEditor> editorRows = editorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                .eq(RightHandEpisodeEditor::getProjectId, projectId)
                .eq(RightHandEpisodeEditor::getDelFlag, NORMAL)
                .orderByAsc(RightHandEpisodeEditor::getEpisodeId, RightHandEpisodeEditor::getId));
        Map<Long, RightHandEpisodeEditor> latestEditorByEpisode = new LinkedHashMap<>();
        editorRows.forEach(row -> latestEditorByEpisode.put(row.getEpisodeId(), row));
        document.setEditors(new ArrayList<>(latestEditorByEpisode.values()));
        sanitizeDocument(document);
        return document;
    }

    private void freezeLipSyncStatuses(ProjectSnapshotDocument document) {
        List<Long> taskIds = document.getAudioRecords().stream()
                .map(RightHandAudioRecord::getSyncMediaTaskId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandMediaTask> tasks = new HashMap<>();
        if (!taskIds.isEmpty()) {
            mediaTaskService
                    .list(Wrappers.<RightHandMediaTask>lambdaQuery()
                            .select(
                                    RightHandMediaTask::getId,
                                    RightHandMediaTask::getStatus,
                                    RightHandMediaTask::getOssUrl)
                            .in(RightHandMediaTask::getId, taskIds))
                    .forEach(task -> tasks.put(task.getId(), task));
        }
        Map<Long, String> statuses = new LinkedHashMap<>();
        for (RightHandAudioRecord record : document.getAudioRecords()) {
            if (record.getId() == null || !Objects.equals(record.getEnableLipSync(), 1)) {
                continue;
            }
            String status;
            if (StrUtil.isNotBlank(record.getSyncVideoUrl())) {
                status = MediaTaskStatus.SUCCEEDED.name();
            } else {
                RightHandMediaTask task = tasks.get(record.getSyncMediaTaskId());
                if (task != null && MediaTaskStatus.FAILED.name().equals(task.getStatus())) {
                    status = MediaTaskStatus.FAILED.name();
                } else if (task != null
                        && MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        && StrUtil.isNotBlank(task.getOssUrl())) {
                    status = MediaTaskStatus.SUCCEEDED.name();
                } else {
                    status = MediaTaskStatus.PROCESSING.name();
                }
            }
            statuses.put(record.getId(), status);
        }
        document.setAudioLipSyncStatuses(statuses);
    }

    private String rebuildDigest(ProjectSnapshotDocument source) {
        ProjectSnapshotDocument document = JSON.parseObject(JSON.toJSONString(source), ProjectSnapshotDocument.class);
        normalizeProjectPublicationMetadata(document);
        canonicalizeDigestMaps(document);
        return sha256(JSON.toJSONString(document));
    }

    private String approvedContentDigest(ProjectSnapshotDocument source) {
        ProjectSnapshotDocument document = JSON.parseObject(JSON.toJSONString(source), ProjectSnapshotDocument.class);
        normalizeProjectPublicationMetadata(document);
        document.getFormImages().removeIf(row -> !IMAGE_COMPLETED.equals(row.getImageStatus()));
        document.getGenerationRecords().removeIf(row -> !Objects.equals(row.getStatus(), GEN_SUCCESS));
        document.getAudioRecords().removeIf(row -> !AUDIO_SUCCEEDED.equals(row.getStatus()));
        document.setVoiceBindingViews(new ArrayList<>());
        document.setAudioLipSyncStatuses(new LinkedHashMap<>());
        document.getEditors().forEach(editor -> {
            editor.setFinalVideoUrl(null);
            editor.setExportStatus(0);
            editor.setExportProgress(0);
        });
        clearUpdateMetadata(document.getProject());
        document.getEpisodes().forEach(this::clearUpdateMetadata);
        document.getScripts().forEach(this::clearUpdateMetadata);
        document.getAssets().forEach(this::clearUpdateMetadata);
        document.getForms().forEach(this::clearUpdateMetadata);
        document.getFormImages().forEach(this::clearUpdateMetadata);
        document.getScenePlots().forEach(this::clearUpdateMetadata);
        document.getStoryboards().forEach(this::clearUpdateMetadata);
        document.getGenerationRecords().forEach(this::clearUpdateMetadata);
        document.getAudioRecords().forEach(this::clearUpdateMetadata);
        document.getAudioAssets().forEach(this::clearUpdateMetadata);
        document.getVoiceBindings().forEach(this::clearUpdateMetadata);
        document.getGenerationConfigs().forEach(this::clearUpdateMetadata);
        document.getEditors().forEach(this::clearUpdateMetadata);
        canonicalizeDigestOrder(document);
        return sha256(JSON.toJSONString(document));
    }

    private void normalizeProjectPublicationMetadata(ProjectSnapshotDocument document) {
        RightHandComicProject project = document.getProject();
        if (project != null) {
            project.setPublishedSnapshotId(null);
            project.setIsPublic(null);
            project.setPublishTime(null);
            project.setAllowPreview(null);
            project.setAllowCopy(null);
            project.setCopyLabel(null);
            project.setCopyCount(null);
            project.setStatusReason(null);
            project.setUpdateBy(null);
            project.setUpdateTime(null);
        }
        document.getEpisodes().forEach(episode -> episode.setStatusReason(null));
    }

    private void canonicalizeDigestOrder(ProjectSnapshotDocument document) {
        sortById(document.getEpisodes(), RightHandComicEpisode::getId);
        sortById(document.getScripts(), RightHandComicScript::getId);
        sortById(document.getAssets(), RightHandRolePropScene::getId);
        sortById(document.getForms(), RightHandRolePropSceneForm::getId);
        sortById(document.getFormImages(), RightHandRolePropSceneFormImage::getId);
        sortById(document.getScenePlots(), RightHandScenePlot::getId);
        sortById(document.getStoryboards(), RightHandStoryboard::getId);
        sortById(document.getGenerationRecords(), RightHandGenRecord::getId);
        sortById(document.getAudioRecords(), RightHandAudioRecord::getId);
        sortById(document.getAudioAssets(), RightHandAudioAsset::getId);
        sortById(document.getVoiceBindings(), RightHandRoleVoiceBinding::getId);
        sortById(document.getVoiceBindingViews(), RoleVoiceBindingVO::getBindingId);
        sortById(document.getGenerationConfigs(), RightHandProjectGenConfig::getId);
        sortById(document.getEditors(), RightHandEpisodeEditor::getId);
        canonicalizeDigestMaps(document);
    }

    private void canonicalizeDigestMaps(ProjectSnapshotDocument document) {
        if (document.getAudioLipSyncStatuses() != null
                && !document.getAudioLipSyncStatuses().isEmpty()) {
            Map<Long, String> sortedStatuses = new LinkedHashMap<>();
            document.getAudioLipSyncStatuses().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.nullsLast(Long::compareTo)))
                    .forEachOrdered(entry -> sortedStatuses.put(entry.getKey(), entry.getValue()));
            document.setAudioLipSyncStatuses(sortedStatuses);
        }
    }

    private <T> void sortById(List<T> rows, Function<T, Long> idExtractor) {
        if (rows != null && rows.size() > 1) {
            rows.sort(Comparator.comparing(idExtractor, Comparator.nullsLast(Long::compareTo)));
        }
    }

    private void clearUpdateMetadata(BaseEntity entity) {
        if (entity != null) {
            entity.setUpdateBy(null);
            entity.setUpdateTime(null);
        }
    }

    private void sanitizeDocument(ProjectSnapshotDocument document) {
        RightHandComicProject project = document.getProject();
        project.setPendingProjectName(null);
        project.setPendingProjectDesc(null);
        project.setPendingCoverUrl(null);
        for (RightHandComicEpisode episode : document.getEpisodes()) {
            episode.setPendingComicTitle(null);
            episode.setPendingComicDesc(null);
            episode.setPendingComicCoverUrl(null);
        }
        for (RightHandGenRecord record : document.getGenerationRecords()) {
            record.setTaskId(null);
            record.setBizSeq(null);
            record.setCostCredits(null);
        }
        for (RightHandAudioRecord record : document.getAudioRecords()) {
            record.setTtsMediaTaskId(null);
            record.setSyncMediaTaskId(null);
            record.setErrorMessage(null);
            record.setComposeBatchId(null);
        }
        for (RightHandAudioAsset asset : document.getAudioAssets()) {
            asset.setMediaTaskId(null);
        }
        for (RightHandRoleVoiceBinding binding : document.getVoiceBindings()) {
            binding.setReferenceAudioId(null);
            binding.setReferenceAudioUrl(null);
            binding.setReferenceAudioDurationMs(null);
        }
        for (RoleVoiceBindingVO binding : document.getVoiceBindingViews()) {
            binding.setReferenceAudioId(null);
            binding.setReferenceAudioUrl(null);
            binding.setReferenceAudioDurationMs(null);
        }
        for (RightHandEpisodeEditor editor : document.getEditors()) {
            editor.setFinalVideoFingerprint(null);
            editor.setPendingVideoUrl(null);
            editor.setPendingVideoFingerprint(null);
            editor.setExportTaskId(null);
            editor.setErrorMsg(null);
            editor.setExportFingerprint(null);
        }
    }

    private int countNodes(ProjectSnapshotDocument d) {
        return 7
                + d.getEpisodes().size()
                + d.getScripts().size()
                + d.getAssets().size()
                + d.getForms().size()
                + d.getFormImages().size()
                + d.getScenePlots().size()
                + d.getStoryboards().size()
                + d.getGenerationRecords().size()
                + d.getAudioRecords().size()
                + d.getAudioAssets().size()
                + d.getVoiceBindings().size()
                + d.getVoiceBindingViews().size()
                + d.getGenerationConfigs().size()
                + d.getEditors().size();
    }

    private void pruneHistoricalSnapshots(Long projectId, Long currentSnapshotId) {
        List<RightHandProjectPublishSnapshot> snapshots =
                snapshotMapper.selectList(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                        .select(RightHandProjectPublishSnapshot::getId, RightHandProjectPublishSnapshot::getCreateTime)
                        .eq(RightHandProjectPublishSnapshot::getProjectId, projectId)
                        .orderByDesc(RightHandProjectPublishSnapshot::getId));
        if (snapshots.size() <= SNAPSHOT_RETENTION_COUNT) {
            return;
        }
        Date cutoff = new Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(SNAPSHOT_RETENTION_DAYS));
        List<Long> candidates = snapshots.stream()
                .skip(SNAPSHOT_RETENTION_COUNT)
                .filter(row -> !Objects.equals(row.getId(), currentSnapshotId))
                .filter(row ->
                        row.getCreateTime() != null && row.getCreateTime().before(cutoff))
                .map(RightHandProjectPublishSnapshot::getId)
                .toList();
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> referenced = new LinkedHashSet<>();
        copyRecordMapper
                .selectList(Wrappers.<RightHandProjectCopyRecord>lambdaQuery()
                        .select(RightHandProjectCopyRecord::getSourceSnapshotId)
                        .in(RightHandProjectCopyRecord::getSourceSnapshotId, candidates))
                .forEach(row -> referenced.add(row.getSourceSnapshotId()));
        List<Long> removable =
                candidates.stream().filter(id -> !referenced.contains(id)).toList();
        if (removable.isEmpty()) {
            return;
        }
        snapshotMediaMapper.delete(Wrappers.<RightHandProjectPublishSnapshotMedia>lambdaQuery()
                .in(RightHandProjectPublishSnapshotMedia::getSnapshotId, removable));
        snapshotMapper.delete(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                .in(RightHandProjectPublishSnapshot::getId, removable));
        log.info(Messages.get(
                "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.15",
                projectId,
                removable.size()));
    }

    private void deleteProjectSnapshotData(Long projectId) {
        List<RightHandProjectCopyRecord> targetRecords =
                copyRecordMapper.selectList(Wrappers.<RightHandProjectCopyRecord>lambdaQuery()
                        .select(RightHandProjectCopyRecord::getId, RightHandProjectCopyRecord::getSourceSnapshotId)
                        .eq(RightHandProjectCopyRecord::getTargetProjectId, projectId));
        Set<Long> candidates = new LinkedHashSet<>();
        targetRecords.forEach(row -> candidates.add(row.getSourceSnapshotId()));
        if (!targetRecords.isEmpty()) {
            copyRecordMapper.delete(Wrappers.<RightHandProjectCopyRecord>lambdaQuery()
                    .eq(RightHandProjectCopyRecord::getTargetProjectId, projectId));
        }

        snapshotMapper
                .selectList(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                        .select(RightHandProjectPublishSnapshot::getId)
                        .eq(RightHandProjectPublishSnapshot::getProjectId, projectId))
                .forEach(row -> candidates.add(row.getId()));
        candidates.remove(null);
        if (candidates.isEmpty()) {
            return;
        }

        removeUnprotectedSnapshots(candidates, projectId, projectId);
    }

    private void removeUnprotectedSnapshots(Set<Long> candidates, Long excludedProjectId, Long logProjectId) {
        candidates.remove(null);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> protectedIds = new LinkedHashSet<>();
        copyRecordMapper
                .selectList(Wrappers.<RightHandProjectCopyRecord>lambdaQuery()
                        .select(RightHandProjectCopyRecord::getSourceSnapshotId)
                        .in(RightHandProjectCopyRecord::getSourceSnapshotId, candidates))
                .forEach(row -> protectedIds.add(row.getSourceSnapshotId()));
        projectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getPublishedSnapshotId,
                                RightHandComicProject::getSourceSnapshotId)
                        .ne(excludedProjectId != null, RightHandComicProject::getId, excludedProjectId)
                        .eq(RightHandComicProject::getDelFlag, NORMAL)
                        .and(wrapper -> wrapper.in(RightHandComicProject::getPublishedSnapshotId, candidates)
                                .or()
                                .in(RightHandComicProject::getSourceSnapshotId, candidates)))
                .forEach(row -> {
                    protectedIds.add(row.getPublishedSnapshotId());
                    protectedIds.add(row.getSourceSnapshotId());
                });
        protectedIds.remove(null);
        List<Long> removable =
                candidates.stream().filter(id -> !protectedIds.contains(id)).toList();
        if (removable.isEmpty()) {
            return;
        }
        snapshotMediaMapper.delete(Wrappers.<RightHandProjectPublishSnapshotMedia>lambdaQuery()
                .in(RightHandProjectPublishSnapshotMedia::getSnapshotId, removable));
        snapshotMapper.delete(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                .in(RightHandProjectPublishSnapshot::getId, removable));
        log.info(Messages.get(
                "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.16",
                logProjectId,
                removable.size()));
    }

    private void saveSnapshotMediaReferences(Long snapshotId, ProjectSnapshotDocument document) {
        Set<String> urls = new LinkedHashSet<>();
        addMedia(urls, document.getProject().getCoverUrl());
        document.getEpisodes().forEach(row -> addMedia(urls, row.getComicCoverUrl()));
        for (RightHandRolePropSceneFormImage row : document.getFormImages()) {
            addMedia(urls, row.getImageUrl());
            collectEmbeddedMedia(urls, row.getReferenceImages());
        }
        for (RightHandGenRecord row : document.getGenerationRecords()) {
            addMedia(urls, row.getFileUrl());
            collectGenerationReferenceMedia(urls, row.getGenParams());
        }
        for (RightHandAudioRecord row : document.getAudioRecords()) {
            addMedia(urls, row.getAudioUrl());
            addMedia(urls, row.getSyncVideoUrl());
        }
        document.getAudioAssets().forEach(row -> addMedia(urls, row.getAudioUrl()));
        for (RightHandRoleVoiceBinding row : document.getVoiceBindings()) {
            addMedia(urls, row.getAvatarUrl());
            addMedia(urls, row.getSampleUrl());
            addMedia(urls, row.getReferenceAudioUrl());
        }
        for (RoleVoiceBindingVO row : document.getVoiceBindingViews()) {
            addMedia(urls, row.getAvatarUrl());
            addMedia(urls, row.getSampleUrl());
        }
        for (RightHandEpisodeEditor row : document.getEditors()) {
            addMedia(urls, row.getCoverUrl());
            addMedia(urls, row.getFinalVideoUrl());
            collectEmbeddedMedia(urls, row.getTimelineJson());
        }
        for (String url : urls) {
            RightHandProjectPublishSnapshotMedia reference = new RightHandProjectPublishSnapshotMedia();
            reference.setSnapshotId(snapshotId);
            reference.setMediaUrlHash(sha256(url));
            reference.setMediaUrl(url);
            if (snapshotMediaMapper.insert(reference) != 1) {
                log.error(Messages.get(
                        "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.17",
                        snapshotId));
                throw new ServiceException(Messages.get(
                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.4"));
            }
        }
    }

    private void collectGenerationReferenceMedia(Set<String> urls, String genParams) {
        if (StrUtil.isBlank(genParams)) {
            return;
        }
        try {
            Object parsed = JSON.parse(genParams);
            if (!(parsed instanceof Map<?, ?> root) || !(root.get("referenceManifest") instanceof List<?> manifest)) {
                return;
            }
            for (Object item : manifest) {
                if (item instanceof Map<?, ?> reference) {
                    Object url = reference.get("url");
                    if (url instanceof String text) {
                        addMedia(urls, text);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void collectEmbeddedMedia(Set<String> urls, String json) {
        if (StrUtil.isBlank(json)) {
            return;
        }
        try {
            collectJsonMedia(urls, JSON.parse(json));
        } catch (Exception ignored) {
        }
    }

    private void collectJsonMedia(Set<String> urls, Object value) {
        if (value instanceof Map<?, ?> map) {
            map.values().forEach(item -> collectJsonMedia(urls, item));
        } else if (value instanceof List<?> list) {
            list.forEach(item -> collectJsonMedia(urls, item));
        } else if (value instanceof String text) {
            addMedia(urls, text);
        }
    }

    private void addMedia(Set<String> urls, String value) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        String trimmed = value.trim();
        String lower = trimmed.toLowerCase();
        if (trimmed.startsWith("/") || lower.startsWith("http://") || lower.startsWith("https://")) {
            String normalized = mediaUrlResolver.toRelativePath(trimmed);
            if (StrUtil.isNotBlank(normalized)) {
                urls.add(normalized.trim());
            }
        }
    }

    private RightHandComicProject requirePublicProject(Long projectId, boolean requireCopy, String lockClause) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.<RightHandComicProject>lambdaQuery()
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getDelFlag, NORMAL)
                .eq(RightHandComicProject::getIsPublic, YES);
        if (StrUtil.isNotBlank(lockClause)) {
            wrapper.last(lockClause);
        }
        // list(wrapper) keeps the caller lock clause without getOne selecting via RowBounds and appending LIMIT.
        RightHandComicProject project =
                projectService.list(wrapper).stream().findFirst().orElse(null);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.18", projectId));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.15"));
        }
        ProjectCaseAccessSummary access = projectCaseAccessService.evaluate(ProjectCaseAccessSubject.builder()
                .projectId(project.getId())
                .projectType(project.getProjectType())
                .isPublic(project.getIsPublic())
                .delFlag(project.getDelFlag())
                .status(project.getStatus())
                .allowPreview(project.getAllowPreview())
                .allowCopy(project.getAllowCopy())
                .publishedSnapshotId(project.getPublishedSnapshotId())
                .build());
        if (requireCopy && !Boolean.TRUE.equals(access.getCanCopyProject())) {
            rejectCaseAccess(projectId, access.getCopyProjectReasonCode(), true);
        }
        if (!requireCopy && !Boolean.TRUE.equals(access.getCanViewProjectContent())) {
            rejectCaseAccess(projectId, access.getViewProjectContentReasonCode(), false);
        }
        return project;
    }

    private void rejectCaseAccess(Long projectId, String reasonCode, boolean copy) {
        log.info(Messages.get(
                "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.19",
                projectId,
                copy ? "COPY" : "PREVIEW",
                reasonCode));
        if (ProjectCaseAccessReason.PROJECT_TYPE_UNSUPPORTED.name().equals(reasonCode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.11"));
        }
        if (ProjectCaseAccessReason.PROJECT_COPY_DISABLED.name().equals(reasonCode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.16"));
        }
        if (ProjectCaseAccessReason.PROJECT_CONTENT_SHARING_DISABLED.name().equals(reasonCode)
                || ProjectCaseAccessReason.PROJECT_CONTENT_NOT_VIEWABLE.name().equals(reasonCode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.17"));
        }
        if (ProjectCaseAccessReason.NO_APPROVED_SNAPSHOT.name().equals(reasonCode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.18"));
        }
        if (ProjectCaseAccessReason.PUBLISHED_SNAPSHOT_UNAVAILABLE.name().equals(reasonCode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.19"));
        }
        throw new ServiceException(
                Messages.get("error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.15"));
    }

    private RightHandProjectPublishSnapshot requireCurrentSnapshot(RightHandComicProject project) {
        if (project.getPublishedSnapshotId() == null) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.20",
                    project.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.18"));
        }
        RightHandProjectPublishSnapshot snapshot =
                snapshotMapper.selectOne(Wrappers.<RightHandProjectPublishSnapshot>lambdaQuery()
                        .eq(RightHandProjectPublishSnapshot::getId, project.getPublishedSnapshotId())
                        .eq(RightHandProjectPublishSnapshot::getProjectId, project.getId()));
        if (snapshot == null) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.21",
                    project.getId(),
                    project.getPublishedSnapshotId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.20"));
        }
        return snapshot;
    }

    private ProjectSnapshotDocument parseDocument(RightHandProjectPublishSnapshot snapshot) {
        if (!Objects.equals(snapshot.getContentHash(), sha256(snapshot.getSnapshotJson()))) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.22",
                    snapshot.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.21"));
        }
        ProjectSnapshotDocument document;
        try {
            document = JSON.parseObject(snapshot.getSnapshotJson(), ProjectSnapshotDocument.class);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.23",
                            snapshot.getId()),
                    e);
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.22"));
        }
        if (document == null || !Objects.equals(document.getSchemaVersion(), SCHEMA_VERSION)) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.24",
                    snapshot.getId(),
                    SCHEMA_VERSION));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.22"));
        }
        return document;
    }

    private RightHandProjectCopyRecord findCopyRecord(Long userId, String requestId) {
        return copyRecordMapper.selectOne(Wrappers.<RightHandProjectCopyRecord>lambdaQuery()
                .eq(RightHandProjectCopyRecord::getUserId, userId)
                .eq(RightHandProjectCopyRecord::getRequestId, requestId));
    }

    private void validateMovieDocument(
            ProjectSnapshotDocument document, RightHandComicProject source, RightHandProjectPublishSnapshot snapshot) {
        if (document.getProject() == null
                || !Objects.equals(document.getProject().getId(), source.getId())
                || !Objects.equals(document.getProject().getProjectType(), MOVIE)) {
            invalidSnapshot(snapshot.getId(), "project", source.getId());
        }
        Set<Long> assetIds = ids(
                document.getAssets().stream().map(RightHandRolePropScene::getId).toList());
        Set<Long> formIds = ids(document.getForms().stream()
                .map(RightHandRolePropSceneForm::getId)
                .toList());
        Set<Long> imageIds = ids(document.getFormImages().stream()
                .map(RightHandRolePropSceneFormImage::getId)
                .toList());
        Set<Long> storyboardIds = ids(document.getStoryboards().stream()
                .map(RightHandStoryboard::getId)
                .toList());
        Set<Long> generationIds = ids(document.getGenerationRecords().stream()
                .map(RightHandGenRecord::getId)
                .toList());
        Set<Long> audioIds = ids(document.getAudioRecords().stream()
                .map(RightHandAudioRecord::getId)
                .toList());
        document.getForms().forEach(row -> requireReference(assetIds, row.getAssetId(), "form.asset", snapshot));
        document.getFormImages().forEach(row -> {
            requireReference(formIds, row.getFormId(), "image.form", snapshot);
            requireReference(assetIds, row.getAssetId(), "image.asset", snapshot);
            requireReference(imageIds, row.getSplitParentImageId(), "image.parent", snapshot);
        });
        document.getScenePlots().forEach(row -> requireReference(assetIds, row.getSceneId(), "plot.scene", snapshot));
        document.getStoryboards().forEach(row -> {
            requireReference(assetIds, row.getSourceSceneId(), "storyboard.scene", snapshot);
            requireReference(generationIds, row.getFinalImageId(), "storyboard.image", snapshot);
            requireReference(generationIds, row.getFinalVideoId(), "storyboard.video", snapshot);
            requireReference(audioIds, row.getFinalAudioId(), "storyboard.audio", snapshot);
        });
        document.getGenerationRecords().forEach(row -> {
            requireReference(storyboardIds, row.getStoryboardId(), "generation.storyboard", snapshot);
            requireReference(generationIds, row.getBaseImageId(), "generation.base", snapshot);
            requireReference(generationIds, row.getFirstImageId(), "generation.first", snapshot);
            requireReference(generationIds, row.getLastImageId(), "generation.last", snapshot);
        });
        document.getAudioRecords()
                .forEach(row -> requireReference(storyboardIds, row.getStoryboardId(), "audio.storyboard", snapshot));
        document.getVoiceBindings()
                .forEach(row -> requireReference(assetIds, row.getAssetId(), "voice.asset", snapshot));
    }

    private Set<Long> ids(List<Long> values) {
        Set<Long> result = new LinkedHashSet<>(values);
        result.remove(null);
        return result;
    }

    private void requireReference(
            Set<Long> ids, Long referencedId, String relation, RightHandProjectPublishSnapshot snapshot) {
        if (referencedId != null && !ids.contains(referencedId)) {
            invalidSnapshot(snapshot.getId(), relation, referencedId);
        }
    }

    private void invalidSnapshot(Long snapshotId, String relation, Long referencedId) {
        log.error(Messages.get(
                "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.25",
                snapshotId,
                relation,
                referencedId));
        throw new ServiceException(
                Messages.get("error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.19"));
    }

    private ProjectSnapshotCopyResultVO reuseCopyResult(RightHandProjectCopyRecord record, Long requestedProjectId) {
        if (!Objects.equals(record.getSourceProjectId(), requestedProjectId)) {
            log.info(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.26",
                    record.getRequestId(),
                    record.getSourceProjectId(),
                    requestedProjectId));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.23"));
        }
        return ProjectSnapshotCopyResultVO.builder()
                .projectId(record.getTargetProjectId())
                .sourceProjectId(record.getSourceProjectId())
                .sourceSnapshotId(record.getSourceSnapshotId())
                .copyLabel(DEFAULT_COPY_LABEL)
                .reused(true)
                .build();
    }

    private Long copyMovieDocument(
            ProjectSnapshotDocument d,
            RightHandComicProject source,
            RightHandProjectPublishSnapshot snapshot,
            ProjectSnapshotCopyRequest request,
            Long userId,
            String operator) {
        Date now = DateUtils.getNowDate();
        RightHandComicProject target = cloneOf(d.getProject(), RightHandComicProject::new);
        target.setId(null);
        target.setUserId(userId);
        target.setProjectName(copyProjectName(request.getProjectName(), source.getProjectName()));
        target.setPendingProjectName(null);
        target.setPendingProjectDesc(null);
        target.setPendingCoverUrl(null);
        target.setCurrentStep(PREVIEW_STEP);
        target.setStatus(PROJECT_STATUS_DRAFT);
        target.setStatusReason(null);
        target.setIsPublic(NORMAL);
        target.setPublishTime(null);
        target.setAllowPreview(NORMAL);
        target.setAllowCopy(NORMAL);
        target.setPublishedSnapshotId(null);
        target.setSourceProjectId(source.getId());
        target.setSourceSnapshotId(snapshot.getId());
        target.setCopyLabel(DEFAULT_COPY_LABEL);
        target.setCopyCount(0L);
        if (Objects.equals("custom", target.getStyleSource())) {
            target.setStyleSource(null);
            target.setStyleAssetId(null);
        }
        resetBase(target, now, operator);
        ensureCopySaved(projectService.save(target) && target.getId() != null, "project", source.getId());
        Long targetId = target.getId();

        for (RightHandComicScript old : d.getScripts()) {
            RightHandComicScript row = cloneOf(old, RightHandComicScript::new);
            row.setId(null);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            resetBase(row, now, operator);
            ensureCopySaved(scriptService.save(row), "script", source.getId());
        }

        Map<Long, Long> assetIds = new HashMap<>();
        for (RightHandRolePropScene old : d.getAssets()) {
            RightHandRolePropScene row = cloneOf(old, RightHandRolePropScene::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            row.setDeleteReason(null);
            row.setDeletedAt(null);
            row.setDeleteTaskId(null);
            resetBase(row, now, operator);
            ensureCopySaved(assetService.save(row) && row.getId() != null, "asset", source.getId());
            assetIds.put(oldId, row.getId());
        }

        Map<Long, Long> formIds = new HashMap<>();
        for (RightHandRolePropSceneForm old : d.getForms()) {
            RightHandRolePropSceneForm row = cloneOf(old, RightHandRolePropSceneForm::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setAssetId(assetIds.get(old.getAssetId()));
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            resetBase(row, now, operator);
            ensureCopySaved(formService.save(row) && row.getId() != null, "asset-form", source.getId());
            formIds.put(oldId, row.getId());
        }

        List<RightHandRolePropSceneFormImage> copyableImages = d.getFormImages().stream()
                .filter(row -> IMAGE_COMPLETED.equals(row.getImageStatus()))
                .toList();
        Map<Long, Long> imageIds = new HashMap<>();
        List<RightHandRolePropSceneFormImage> copiedImages = new ArrayList<>();
        for (RightHandRolePropSceneFormImage old : copyableImages) {
            RightHandRolePropSceneFormImage row = cloneOf(old, RightHandRolePropSceneFormImage::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setFormId(formIds.get(old.getFormId()));
            row.setAssetId(assetIds.get(old.getAssetId()));
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            row.setSplitParentImageId(null);
            row.setBatchNo(null);
            row.setFailReason(null);
            resetBase(row, now, operator);
            ensureCopySaved(formImageService.save(row) && row.getId() != null, "form-image", source.getId());
            imageIds.put(oldId, row.getId());
            copiedImages.add(row);
        }
        for (int i = 0; i < copyableImages.size(); i++) {
            Long parent = imageIds.get(copyableImages.get(i).getSplitParentImageId());
            if (parent != null) {
                RightHandRolePropSceneFormImage row = copiedImages.get(i);
                row.setSplitParentImageId(parent);
                ensureCopySaved(formImageService.updateById(row), "form-parent", source.getId());
            }
        }

        for (RightHandScenePlot old : d.getScenePlots()) {
            RightHandScenePlot row = cloneOf(old, RightHandScenePlot::new);
            row.setId(null);
            row.setSceneId(assetIds.get(old.getSceneId()));
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            resetBase(row, now, operator);
            ensureCopySaved(scenePlotService.save(row), "scene-plot", source.getId());
        }

        Map<Long, Long> storyboardIds = new HashMap<>();
        List<RightHandStoryboard> copiedStoryboards = new ArrayList<>();
        for (RightHandStoryboard old : d.getStoryboards()) {
            RightHandStoryboard row = cloneOf(old, RightHandStoryboard::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            row.setSourceSceneId(assetIds.get(old.getSourceSceneId()));
            row.setBatchId(null);
            row.setFinalImageId(null);
            row.setFinalVideoId(null);
            row.setFinalAudioId(null);
            resetBase(row, now, operator);
            ensureCopySaved(storyboardService.save(row) && row.getId() != null, "storyboard", source.getId());
            storyboardIds.put(oldId, row.getId());
            copiedStoryboards.add(row);
        }

        List<RightHandGenRecord> copyableGenerationRecords = d.getGenerationRecords().stream()
                .filter(row -> Objects.equals(row.getStatus(), GEN_SUCCESS))
                .toList();
        Map<Long, Long> genIds = new HashMap<>();
        List<RightHandGenRecord> copiedGen = new ArrayList<>();
        for (RightHandGenRecord old : copyableGenerationRecords) {
            RightHandGenRecord row = cloneOf(old, RightHandGenRecord::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setUserId(userId);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setStoryboardId(storyboardIds.get(old.getStoryboardId()));
            row.setTaskId(null);
            row.setBizSeq(null);
            row.setCostCredits(null);
            row.setBaseImageId(null);
            row.setFirstImageId(null);
            row.setLastImageId(null);
            resetBase(row, now, operator);
            ensureCopySaved(genRecordService.save(row) && row.getId() != null, "gen-record", source.getId());
            genIds.put(oldId, row.getId());
            copiedGen.add(row);
        }
        for (int i = 0; i < copyableGenerationRecords.size(); i++) {
            RightHandGenRecord old = copyableGenerationRecords.get(i);
            RightHandGenRecord row = copiedGen.get(i);
            row.setBaseImageId(genIds.get(old.getBaseImageId()));
            row.setFirstImageId(genIds.get(old.getFirstImageId()));
            row.setLastImageId(genIds.get(old.getLastImageId()));
            ensureCopySaved(genRecordService.updateById(row), "gen-reference", source.getId());
        }

        List<RightHandAudioRecord> copyableAudioRecords = d.getAudioRecords().stream()
                .filter(row -> AUDIO_SUCCEEDED.equals(row.getStatus()))
                .toList();
        Map<Long, Long> audioIds = new HashMap<>();
        for (RightHandAudioRecord old : copyableAudioRecords) {
            RightHandAudioRecord row = cloneOf(old, RightHandAudioRecord::new);
            Long oldId = row.getId();
            row.setId(null);
            row.setUserId(userId);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setStoryboardId(storyboardIds.get(old.getStoryboardId()));
            row.setTtsMediaTaskId(null);
            row.setSyncMediaTaskId(null);
            row.setErrorMessage(null);
            row.setComposeBatchId(null);
            resetBase(row, now, operator);
            ensureCopySaved(audioRecordService.save(row) && row.getId() != null, "audio-record", source.getId());
            audioIds.put(oldId, row.getId());
        }

        for (RightHandAudioAsset old : d.getAudioAssets()) {
            Long newAudioRecordId = audioIds.get(old.getAudioRecordId());
            if (newAudioRecordId == null) {
                continue;
            }
            RightHandAudioAsset row = cloneOf(old, RightHandAudioAsset::new);
            row.setId(null);
            row.setUserId(userId);
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setStoryboardId(storyboardIds.get(old.getStoryboardId()));
            row.setAudioRecordId(newAudioRecordId);
            row.setMediaTaskId(null);
            resetBase(row, now, operator);
            ensureCopySaved(audioAssetService.save(row), "audio-asset", source.getId());
        }

        for (int i = 0; i < d.getStoryboards().size(); i++) {
            RightHandStoryboard old = d.getStoryboards().get(i);
            RightHandStoryboard row = copiedStoryboards.get(i);
            row.setFinalImageId(genIds.get(old.getFinalImageId()));
            row.setFinalVideoId(genIds.get(old.getFinalVideoId()));
            row.setFinalAudioId(audioIds.get(old.getFinalAudioId()));
            ensureCopySaved(storyboardService.updateById(row), "storyboard-final", source.getId());
        }

        for (RightHandRoleVoiceBinding old : d.getVoiceBindings()) {
            RightHandRoleVoiceBinding row = cloneOf(old, RightHandRoleVoiceBinding::new);
            row.setId(null);
            row.setAssetId(assetIds.get(old.getAssetId()));
            row.setProjectId(targetId);
            row.setEpisodeId(MOVIE_EPISODE_ID);
            row.setUserId(userId);
            row.setReferenceAudioId(null);
            row.setReferenceAudioUrl(null);
            row.setReferenceAudioDurationMs(null);
            resetBase(row, now, operator);
            ensureCopySaved(voiceBindingService.save(row), "voice-binding", source.getId());
        }

        for (RightHandProjectGenConfig old : d.getGenerationConfigs()) {
            RightHandProjectGenConfig row = cloneOf(old, RightHandProjectGenConfig::new);
            row.setId(null);
            row.setProjectId(targetId);
            row.setUserId(userId);
            resetBase(row, now, operator);
            ensureCopySaved(projectGenConfigMapper.insert(row) == 1, "gen-config", source.getId());
        }

        d.getEditors().stream()
                .filter(it -> Objects.equals(it.getEpisodeId(), MOVIE_EPISODE_ID))
                .findFirst()
                .ifPresent(old -> {
                    RightHandEpisodeEditor row = cloneOf(old, RightHandEpisodeEditor::new);
                    row.setId(null);
                    row.setProjectId(targetId);
                    row.setEpisodeId(MOVIE_EPISODE_ID);
                    row.setUserId(userId);
                    row.setTimelineJson(remapTimeline(old.getTimelineJson(), storyboardIds, genIds, audioIds));
                    row.setFinalVideoUrl(null);
                    row.setFinalVideoFingerprint(null);
                    row.setPendingVideoUrl(null);
                    row.setPendingVideoFingerprint(null);
                    row.setExportStatus(0);
                    row.setExportProgress(0);
                    row.setExportTaskId(null);
                    row.setErrorMsg(null);
                    row.setExportFingerprint(null);
                    resetBase(row, now, operator);
                    ensureCopySaved(editorService.save(row), "timeline", source.getId());
                });
        return targetId;
    }

    private void ensureCopySaved(boolean saved, String stage, Long sourceProjectId) {
        if (!saved) {
            log.error(Messages.get(
                    "log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.27",
                    sourceProjectId,
                    stage));
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.24"));
        }
    }

    private ProjectSnapshotPreviewVO buildPreview(
            RightHandComicProject project, RightHandProjectPublishSnapshot snapshot, ProjectSnapshotDocument d) {
        ProjectSnapshotStageAssembler.Contracts contracts = snapshotStageAssembler.assemble(d, snapshot.getId());
        List<ProjectSnapshotPreviewVO.FlowNode> nodes = new ArrayList<>();
        List<ProjectSnapshotPreviewVO.FlowEdge> edges = new ArrayList<>();
        String[] names = {"项目设置", "剧本创作", "素材准备", "分镜设计", "视频生成", "音画同步", "预览工程"};
        for (int i = 0; i < names.length; i++) {
            int stage = i + 1;
            String id = "stage:" + stage;
            nodes.add(node(
                    id,
                    "stage",
                    String.valueOf(stage),
                    names[i],
                    stage,
                    "StageMarker",
                    null,
                    new LinkedHashMap<>(),
                    null));
            if (stage > 1) {
                edges.add(edge("stage:" + (stage - 1), id, "next"));
            }
        }
        nodes.add(node(
                "project:" + project.getId(),
                "project",
                "1",
                d.getProject().getProjectName(),
                0,
                "UserProjectVO(public-projection)",
                API_PATH + "/user/project/detail",
                contracts.project(),
                null));
        edges.add(edge("stage:1", "project:" + project.getId(), "contains"));

        for (RightHandComicEpisode episode : d.getEpisodes()) {
            addItem(
                    nodes,
                    edges,
                    "1",
                    "episode",
                    episode.getId(),
                    episode.getComicTitle(),
                    "UserEpisodeVO(public-projection)",
                    API_PATH + "/user/episode/list",
                    contracts.episodes().get(episode.getId()),
                    snapshotMeta("currentStep", episode.getCurrentStep()));
        }

        for (RightHandComicScript script : d.getScripts()) {
            if (!contracts.scripts().containsKey(script.getId())) {
                continue;
            }
            addItem(
                    nodes,
                    edges,
                    "2",
                    "script",
                    script.getId(),
                    "剧本 " + script.getId(),
                    "UserScriptVO(public-projection)",
                    API_PATH + "/user/script/detailByProject",
                    contracts.scripts().get(script.getId()),
                    null);
        }
        for (RightHandRolePropScene asset : d.getAssets()) {
            addItem(
                    nodes,
                    edges,
                    "3",
                    "asset",
                    asset.getId(),
                    asset.getName(),
                    "RpsAssetVO(public-projection)",
                    API_PATH + "/user/asset/rps/list",
                    contracts.assets().get(asset.getId()),
                    snapshotMeta("episodeId", asset.getEpisodeId()));
        }
        for (RightHandScenePlot plot : d.getScenePlots()) {
            addItem(
                    nodes,
                    edges,
                    "3",
                    "scene-plot",
                    plot.getId(),
                    "场次 " + plot.getSceneCode(),
                    "ProjectSnapshotScenePlot",
                    null,
                    contracts.scenePlots().get(plot.getId()),
                    null);
        }
        for (RightHandStoryboard storyboard : d.getStoryboards()) {
            addItem(
                    nodes,
                    edges,
                    "4",
                    "storyboard",
                    storyboard.getId(),
                    storyboard.getTitle(),
                    "StoryboardVO(list,public-projection)",
                    API_PATH + "/user/storyboard/list",
                    contracts.storyboards().get(storyboard.getId()),
                    null);
        }
        for (RightHandProjectGenConfig config : d.getGenerationConfigs()) {
            addItem(
                    nodes,
                    edges,
                    "5",
                    "generation-config",
                    config.getId(),
                    config.getSceneCode(),
                    "ProjectGenConfigVO(frozen-selection,public-projection)",
                    API_PATH + "/user/project/gen-config/get",
                    contracts.generationConfigs().get(config.getId()),
                    null);
        }
        for (RightHandGenRecord record : d.getGenerationRecords()) {
            addItem(
                    nodes,
                    edges,
                    "5",
                    "media",
                    record.getId(),
                    record.getGenType() + " " + record.getId(),
                    "GenRecordVO(public-projection)",
                    API_PATH + "/user/storyboard/record/list-by-storyboard",
                    contracts.generationRecords().get(record.getId()),
                    null);
            if (record.getStoryboardId() != null) {
                edges.add(edge("storyboard:" + record.getStoryboardId(), "media:" + record.getId(), "produces"));
            }
        }
        for (RightHandAudioRecord record : d.getAudioRecords()) {
            addItem(
                    nodes,
                    edges,
                    "6",
                    "audio",
                    record.getId(),
                    "配音 " + record.getId(),
                    "AudioTaskVO(public-projection)",
                    API_PATH + "/user/storyboard/audio/detail",
                    contracts.audioRecords().get(record.getId()),
                    contracts.audioMeta().get(record.getId()));
            if (record.getStoryboardId() != null) {
                edges.add(edge("storyboard:" + record.getStoryboardId(), "audio:" + record.getId(), "voices"));
            }
        }
        for (RightHandRoleVoiceBinding binding : d.getVoiceBindings()) {
            if (!NORMAL.equals(binding.getStatus())) {
                continue;
            }
            addItem(
                    nodes,
                    edges,
                    "6",
                    "voice-binding",
                    binding.getId(),
                    binding.getVoiceName(),
                    "RoleVoiceBindingVO(public-projection)",
                    API_PATH + "/user/asset/rps/voice/query",
                    contracts.voiceBindings().get(binding.getId()),
                    snapshotMeta("episodeId", binding.getEpisodeId()));
            if (binding.getAssetId() != null) {
                edges.add(edge("asset:" + binding.getAssetId(), "voice-binding:" + binding.getId(), "voices"));
            }
        }
        d.getEditors().forEach(editor -> {
            addItem(
                    nodes,
                    edges,
                    "7",
                    "timeline",
                    editor.getId(),
                    "预览时间线",
                    "EpisodeTimelineResult(public-projection)",
                    API_PATH + "/user/episode/timeline/get",
                    contracts.timelines().get(editor.getId()),
                    null);
        });
        return ProjectSnapshotPreviewVO.builder()
                .projectId(project.getId())
                .projectName(project.getProjectName())
                .projectType(project.getProjectType())
                .snapshotId(snapshot.getId())
                .revisionNo(snapshot.getRevisionNo())
                .schemaVersion(snapshot.getSchemaVersion())
                .snapshotHash(snapshot.getContentHash())
                .publishedAt(snapshot.getCreateTime())
                .allowPreview(true)
                .allowCopy(YES.equals(project.getAllowCopy()))
                .copyLabel(effectiveCopyLabel(project))
                .nodes(nodes)
                .edges(edges)
                .build();
    }

    private void addItem(
            List<ProjectSnapshotPreviewVO.FlowNode> nodes,
            List<ProjectSnapshotPreviewVO.FlowEdge> edges,
            String stage,
            String type,
            Long sourceId,
            String title,
            String contract,
            String sourceEndpoint,
            Object data,
            Map<String, Object> snapshotMeta) {
        String id = type + ":" + sourceId;
        nodes.add(node(
                id,
                type,
                stage,
                StrUtil.blankToDefault(title, type),
                nodes.size(),
                contract,
                sourceEndpoint,
                data,
                snapshotMeta));
        edges.add(edge("stage:" + stage, id, "contains"));
    }

    private ProjectSnapshotPreviewVO.FlowNode node(
            String id,
            String type,
            String stage,
            String title,
            Integer order,
            String contract,
            String sourceEndpoint,
            Object data,
            Map<String, Object> snapshotMeta) {
        return ProjectSnapshotPreviewVO.FlowNode.builder()
                .id(id)
                .type(type)
                .stage(stage)
                .title(title)
                .order(order)
                .contract(contract)
                .sourceEndpoint(sourceEndpoint)
                .data(data)
                .snapshotMeta(snapshotMeta)
                .build();
    }

    private ProjectSnapshotPreviewVO.FlowEdge edge(String source, String target, String relation) {
        return ProjectSnapshotPreviewVO.FlowEdge.builder()
                .id(source + "->" + target)
                .source(source)
                .target(target)
                .relation(relation)
                .build();
    }

    private Map<String, Object> snapshotMeta(String key, Object value) {
        if (value == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(key, value);
        return result;
    }

    private String effectiveCopyLabel(RightHandComicProject project) {
        return project.getSourceProjectId() == null
                ? null
                : StrUtil.blankToDefault(project.getCopyLabel(), DEFAULT_COPY_LABEL);
    }

    private String copyProjectName(String requested, String sourceName) {
        String name = StrUtil.isNotBlank(requested)
                ? requested.trim()
                : StrUtil.blankToDefault(
                                sourceName,
                                Messages.get(
                                        "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.27"))
                        + " - 副本";
        int codePoints = name.codePointCount(0, name.length());
        return codePoints <= 100 ? name : name.substring(0, name.offsetByCodePoints(0, 100));
    }

    private String remapTimeline(
            String timeline, Map<Long, Long> storyboardIds, Map<Long, Long> genIds, Map<Long, Long> audioIds) {
        if (StrUtil.isBlank(timeline)) {
            return timeline;
        }
        try {
            Object root = JSON.parse(timeline);
            remapJsonValue(root, storyboardIds, genIds, audioIds);
            return JSON.toJSONString(root);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.28"),
                    e);
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.25"));
        }
    }

    @SuppressWarnings("unchecked")
    private void remapJsonValue(
            Object value, Map<Long, Long> storyboardIds, Map<Long, Long> genIds, Map<Long, Long> audioIds) {
        if (value instanceof Map<?, ?> rawMap) {
            Map<Object, Object> map = (Map<Object, Object>) rawMap;
            for (Map.Entry<Object, Object> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object current = entry.getValue();
                if (current instanceof Number number) {
                    Long oldId = number.longValue();
                    if ("storyboardId".equals(key)) {
                        entry.setValue(storyboardIds.get(oldId));
                        continue;
                    }
                    if ("genRecordId".equals(key)) {
                        entry.setValue(genIds.get(oldId));
                        continue;
                    }
                    if ("audioRecordId".equals(key)) {
                        entry.setValue(audioIds.get(oldId));
                        continue;
                    }
                }
                remapJsonValue(current, storyboardIds, genIds, audioIds);
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                remapJsonValue(item, storyboardIds, genIds, audioIds);
            }
        }
    }

    private <T> T cloneOf(T source, Supplier<T> supplier) {
        T target = supplier.get();
        BeanUtils.copyProperties(source, target);
        return target;
    }

    private void resetBase(BaseEntity entity, Date now, String operator) {
        entity.setSearchValue(null);
        entity.setParams(null);
        entity.setCreateBy(operator);
        entity.setCreateTime(now);
        entity.setUpdateBy(operator);
        entity.setUpdateTime(now);
        entity.setRemark(null);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte item : bytes) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.project.snapshot.service.impl.project_snapshot_service_impl.29"),
                    e);
            throw new ServiceException(Messages.get(
                    "error.application_core.project.snapshot.service.impl.project_snapshot_service_impl.26"));
        }
    }
}
