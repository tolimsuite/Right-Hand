package cn.tolim.righthand.application.core.compose.listener;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchSlotCoordinator;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ComposeResultListener {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final Long MOVIE_EPISODE_ID = 0L;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;

    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Resource
    private IRightHandExtractTaskService rightHandExtractTaskService;

    @Resource
    private ComposeBatchSlotCoordinator composeBatchSlotCoordinator;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @EventListener
    @Order(300)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        try {
            RightHandMediaTask task = rightHandMediaTaskMapper.selectById(event.getTaskId());
            if (Objects.isNull(task) || !ComposeConstants.MEDIA_TYPE_COMPOSE.equals(task.getMediaType())) {
                return;
            }
            if (cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext.isBudgetManagedBizTaskType(
                    task.getBizTaskType())) {
                return;
            }
            if (!MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus()) || StrUtil.isBlank(task.getOssUrl())) {
                log.warn(Messages.get("log.application_core.compose.listener.compose_result_listener.1", task.getId()));
                return;
            }
            String category = task.getCallbackCategory();
            if (ComposeConstants.CALLBACK_EPISODE_EDITOR.equalsIgnoreCase(category)) {
                writeEpisodeEditor(task);
            } else {
                writeGenRecord(task);
            }
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.compose.listener.compose_result_listener.2", event.getTaskId()),
                    ex);
        }
    }

    private void writeEpisodeEditor(RightHandMediaTask task) {
        if (Objects.isNull(task.getCallbackRecordId())) {
            log.warn(Messages.get("log.application_core.compose.listener.compose_result_listener.3", task.getId()));
            return;
        }
        RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper
                .selectList(new LambdaQueryWrapper<RightHandEpisodeEditor>()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getProjectId,
                                RightHandEpisodeEditor::getEpisodeId,
                                RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getFinalVideoFingerprint,
                                RightHandEpisodeEditor::getPendingVideoUrl,
                                RightHandEpisodeEditor::getPendingVideoFingerprint,
                                RightHandEpisodeEditor::getExportStatus,
                                RightHandEpisodeEditor::getExportTaskId,
                                RightHandEpisodeEditor::getExportFingerprint)
                        .eq(RightHandEpisodeEditor::getId, task.getCallbackRecordId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(editor)) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.4",
                    task.getId(),
                    task.getCallbackRecordId()));
            return;
        }
        if (!Objects.equals(String.valueOf(task.getId()), editor.getExportTaskId())) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.5",
                    task.getId(),
                    editor.getId(),
                    editor.getExportTaskId()));
            return;
        }
        Integer contentStatus = resolveContentStatus(editor);
        String exportFingerprint = editor.getExportFingerprint();

        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, editor.getId());
        update.eq(RightHandEpisodeEditor::getExportTaskId, String.valueOf(task.getId()));
        update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        String slot;
        if (isAuditing(contentStatus)) {
            String auditedFingerprint = StrUtil.isNotBlank(editor.getPendingVideoUrl())
                    ? editor.getPendingVideoFingerprint()
                    : editor.getFinalVideoFingerprint();
            update.set(RightHandEpisodeEditor::getExportFingerprint, auditedFingerprint);
            slot = "ignored-auditing";
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.6", task.getId(), editor.getId()));
        } else if (isAuditPassed(contentStatus)
                && StrUtil.isNotBlank(editor.getFinalVideoFingerprint())
                && Objects.equals(exportFingerprint, editor.getFinalVideoFingerprint())) {
            update.set(RightHandEpisodeEditor::getPendingVideoUrl, null);
            update.set(RightHandEpisodeEditor::getPendingVideoFingerprint, null);
            slot = "reused-final";
        } else if (isAuditPassed(contentStatus)) {
            update.set(RightHandEpisodeEditor::getPendingVideoUrl, task.getOssUrl());
            update.set(RightHandEpisodeEditor::getPendingVideoFingerprint, exportFingerprint);
            slot = "pending";
        } else {
            update.set(RightHandEpisodeEditor::getFinalVideoUrl, task.getOssUrl());
            update.set(RightHandEpisodeEditor::getFinalVideoFingerprint, exportFingerprint);
            update.set(RightHandEpisodeEditor::getPendingVideoUrl, null);
            update.set(RightHandEpisodeEditor::getPendingVideoFingerprint, null);
            slot = "final";
        }
        update.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_SUCCESS);
        update.set(RightHandEpisodeEditor::getExportProgress, 100);
        update.set(RightHandEpisodeEditor::getErrorMsg, null);
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        int updated = rightHandEpisodeEditorMapper.update(null, update);
        if (updated != 1) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.7", task.getId(), editor.getId()));
            return;
        }
        log.info(Messages.get(
                "log.application_core.compose.listener.compose_result_listener.8",
                task.getId(),
                task.getCallbackRecordId(),
                slot));
        markAuditableAfterExport(task.getCallbackRecordId());
        composeBatchSlotCoordinator.releaseExport(editor.getId(), String.valueOf(task.getId()));
    }

    private Integer resolveContentStatus(RightHandEpisodeEditor editor) {
        if (Objects.isNull(editor.getProjectId()) || Objects.isNull(editor.getEpisodeId())) {
            return null;
        }
        if (Objects.equals(editor.getEpisodeId(), MOVIE_EPISODE_ID)) {
            RightHandComicProject project = rightHandComicProjectService
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(RightHandComicProject::getId, RightHandComicProject::getStatus)
                            .eq(RightHandComicProject::getId, editor.getProjectId())
                            .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            return Objects.isNull(project) ? null : project.getStatus();
        }
        RightHandComicEpisode episode = rightHandComicEpisodeService
                .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId, RightHandComicEpisode::getStatus)
                        .eq(RightHandComicEpisode::getId, editor.getEpisodeId())
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.isNull(episode) ? null : episode.getStatus();
    }

    private boolean isAuditing(Integer contentStatus) {
        return Objects.equals(contentStatus, ProjectStatusEnum.AUDITING.getValue());
    }

    private boolean isAuditPassed(Integer contentStatus) {
        return Objects.equals(contentStatus, ProjectStatusEnum.AUDIT_PASSED.getValue());
    }

    private void markAuditableAfterExport(Long episodeEditorId) {
        try {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper
                    .selectList(new LambdaQueryWrapper<RightHandEpisodeEditor>()
                            .select(
                                    RightHandEpisodeEditor::getId,
                                    RightHandEpisodeEditor::getProjectId,
                                    RightHandEpisodeEditor::getEpisodeId)
                            .eq(RightHandEpisodeEditor::getId, episodeEditorId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(editor)
                    || Objects.isNull(editor.getProjectId())
                    || Objects.isNull(editor.getEpisodeId())) {
                return;
            }
            if (Objects.equals(editor.getEpisodeId(), MOVIE_EPISODE_ID)) {
                boolean updated = rightHandComicProjectService.update(Wrappers.<RightHandComicProject>lambdaUpdate()
                        .eq(RightHandComicProject::getId, editor.getProjectId())
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .in(
                                RightHandComicProject::getStatus,
                                ProjectStatusEnum.DRAFT.getValue(),
                                ProjectStatusEnum.PROCESSING.getValue())
                        .set(RightHandComicProject::getStatus, ProjectStatusEnum.FINISHED_UNSUBMITTED.getValue())
                        .set(RightHandComicProject::getUpdateTime, new Date()));
                if (updated) {
                    log.info(Messages.get(
                            "log.application_core.compose.listener.compose_result_listener.9", editor.getProjectId()));
                }
                return;
            }
            boolean updated = rightHandComicEpisodeService.update(Wrappers.<RightHandComicEpisode>lambdaUpdate()
                    .eq(RightHandComicEpisode::getId, editor.getEpisodeId())
                    .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                    .in(
                            RightHandComicEpisode::getStatus,
                            EpisodeStatusEnum.DRAFT.getValue(),
                            EpisodeStatusEnum.PROCESSING.getValue())
                    .set(RightHandComicEpisode::getStatus, EpisodeStatusEnum.FINISHED_UNAUDITED.getValue())
                    .set(RightHandComicEpisode::getUpdateTime, new Date()));
            if (updated) {
                log.info(Messages.get(
                        "log.application_core.compose.listener.compose_result_listener.10",
                        editor.getProjectId(),
                        editor.getEpisodeId()));
            }
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.compose.listener.compose_result_listener.11", episodeEditorId),
                    ex);
        }
    }

    private void writeGenRecord(RightHandMediaTask task) {
        if (StrUtil.startWith(task.getComposeBatchId(), "cb_")) {
            batchParentSubmissionGuard.execute("voiceover:" + task.getComposeBatchId(), () -> {
                writeGenRecordGuarded(task);
                return null;
            });
            return;
        }
        if (Objects.nonNull(task.getParentTaskId())) {
            String executionTraceId = extractParentExecutionTrace(task);
            try {
                batchParentSubmissionGuard.executeManagedBusinessCommit(
                        task.getParentTaskId(), executionTraceId, () -> {
                            writeGenRecordGuarded(task);
                            return null;
                        });
            } catch (BatchTaskExecutionRejectedException rejected) {
                log.info(Messages.get(
                        "log.application_core.compose.listener.compose_result_listener.12",
                        task.getId(),
                        task.getParentTaskId()));
            }
            return;
        }
        writeGenRecordGuarded(task);
    }

    private void writeGenRecordGuarded(RightHandMediaTask task) {
        if (isCancelledStoryboardAudioParent(task.getParentTaskId())) {
            log.info(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.13",
                    task.getId(),
                    task.getParentTaskId()));
            return;
        }
        if (isCancelledVoiceoverBatch(task.getComposeBatchId())) {
            log.info(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.14",
                    task.getId(),
                    task.getComposeBatchId()));
            composeBatchSlotCoordinator.releaseVoiceover(task.getComposeBatchId());
            return;
        }
        if (StrUtil.isNotBlank(task.getProviderTaskId())) {
            Long existed = rightHandGenRecordMapper.selectCount(new LambdaQueryWrapper<RightHandGenRecord>()
                    .eq(RightHandGenRecord::getTaskId, task.getProviderTaskId())
                    .eq(RightHandGenRecord::getGenType, ComposeConstants.GEN_TYPE_COMPOSE)
                    .eq(RightHandGenRecord::getDelFlag, "0"));
            if (Objects.nonNull(existed) && existed > 0) {
                log.info(Messages.get(
                        "log.application_core.compose.listener.compose_result_listener.15",
                        task.getId(),
                        task.getProviderTaskId()));
                composeBatchSlotCoordinator.releaseVoiceover(task.getComposeBatchId());
                return;
            }
        }
        RightHandAudioRecord sourceAudioRecord = loadFirstAudioRecord(task.getComposeBatchId());
        Long storyboardId = Objects.nonNull(task.getCallbackRecordId())
                ? task.getCallbackRecordId()
                : (Objects.isNull(sourceAudioRecord) ? null : sourceAudioRecord.getStoryboardId());
        if (Objects.isNull(storyboardId)) {
            log.error(Messages.get(
                    "log.application_core.compose.listener.compose_result_listener.16",
                    task.getId(),
                    task.getComposeBatchId()));
            return;
        }
        Long projectId = Objects.nonNull(task.getProjectId())
                ? task.getProjectId()
                : (Objects.isNull(sourceAudioRecord) ? null : sourceAudioRecord.getProjectId());
        Long episodeId = Objects.nonNull(task.getEpisodeId())
                ? task.getEpisodeId()
                : (Objects.isNull(sourceAudioRecord) ? null : sourceAudioRecord.getEpisodeId());
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(task.getUserId());
        record.setProjectId(projectId);
        record.setEpisodeId(episodeId);
        record.setStoryboardId(storyboardId);
        record.setGenType(ComposeConstants.GEN_TYPE_COMPOSE);
        record.setFileUrl(task.getOssUrl());
        record.setTaskId(task.getProviderTaskId());
        record.setStatus(ComposeConstants.GEN_STATUS_SUCCESS);
        record.setVideoDuration(task.getOutputDurationSeconds());
        record.setIsSelected(0);
        record.setDelFlag("0");
        record.setCreateTime(new Date());
        rightHandGenRecordMapper.insert(record);
        log.info(Messages.get(
                "log.application_core.compose.listener.compose_result_listener.17",
                task.getId(),
                record.getId(),
                task.getComposeBatchId()));
        composeBatchSlotCoordinator.releaseVoiceover(task.getComposeBatchId());
    }

    private String extractParentExecutionTrace(RightHandMediaTask task) {
        if (Objects.isNull(task) || StrUtil.isBlank(task.getRequestJson())) {
            return null;
        }
        try {
            return com.alibaba.fastjson2.JSON.parseObject(task.getRequestJson()).getString("parentExecutionTraceId");
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.compose.listener.compose_result_listener.18", task.getId()));
            return null;
        }
    }

    private boolean isCancelledVoiceoverBatch(String composeBatchId) {
        if (StrUtil.isBlank(composeBatchId)) {
            return false;
        }
        Long cancelled = rightHandAudioRecordMapper.selectCount(new LambdaQueryWrapper<RightHandAudioRecord>()
                .eq(RightHandAudioRecord::getComposeBatchId, composeBatchId)
                .eq(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name())
                .eq(RightHandAudioRecord::getErrorMessage, "用户取消")
                .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
        return cancelled != null && cancelled > 0;
    }

    private boolean isCancelledStoryboardAudioParent(Long parentTaskId) {
        if (Objects.isNull(parentTaskId)) {
            return false;
        }
        RightHandExtractTask parent = rightHandExtractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.isNull(parent) || !"storyboard_audio_generate".equals(parent.getTaskType())) {
            return false;
        }
        return "CANCELLED".equals(parent.getStatus())
                || ("FAILED".equals(parent.getStatus()) && "用户取消".equals(parent.getErrorMessage()));
    }

    private RightHandAudioRecord loadFirstAudioRecord(String composeBatchId) {
        if (StrUtil.isBlank(composeBatchId)) {
            return null;
        }
        return rightHandAudioRecordMapper
                .selectList(new LambdaQueryWrapper<RightHandAudioRecord>()
                        .select(
                                RightHandAudioRecord::getId, RightHandAudioRecord::getProjectId,
                                RightHandAudioRecord::getEpisodeId, RightHandAudioRecord::getStoryboardId)
                        .eq(RightHandAudioRecord::getComposeBatchId, composeBatchId)
                        .eq(RightHandAudioRecord::getDelFlag, "0")
                        .isNotNull(RightHandAudioRecord::getStoryboardId)
                        .orderByAsc(RightHandAudioRecord::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }
}
