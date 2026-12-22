package cn.tolim.righthand.application.core.compose.listener;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.domain.ComposeCommand;
import cn.tolim.righthand.application.core.compose.domain.ComposeGroup;
import cn.tolim.righthand.application.core.compose.domain.ComposePendingContext;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchSlotCoordinator;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchStore;
import cn.tolim.righthand.application.core.compose.service.CoreComposeService;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(300)
@RequiredArgsConstructor
public class ComposeAudioReadyListener {

    private static final String BIZ_TYPE_AUDIO_RECORD = ComposeConstants.BIZ_TASK_TYPE_AUDIO_RECORD;

    private static final double MS_PER_SECOND = 1000.0;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;

    private final ComposeBatchStore composeBatchStore;

    private final ComposeBatchSlotCoordinator composeBatchSlotCoordinator;

    private final BatchParentSubmissionGuard batchParentSubmissionGuard;

    private final CoreComposeService coreComposeService;

    private final MediaUrlResolver mediaUrlResolver;

    @EventListener
    @Order(300)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        try {
            RightHandMediaTask mediaTask = rightHandMediaTaskMapper.selectById(event.getTaskId());
            if (Objects.isNull(mediaTask)
                    || !BIZ_TYPE_AUDIO_RECORD.equalsIgnoreCase(mediaTask.getBizTaskType())
                    || Objects.isNull(mediaTask.getBizTaskId())) {
                return;
            }
            RightHandAudioRecord audioRecord = rightHandAudioRecordMapper.selectById(mediaTask.getBizTaskId());
            if (Objects.isNull(audioRecord) || StrUtil.isBlank(audioRecord.getComposeBatchId())) {
                return;
            }
            handleBatch(audioRecord.getComposeBatchId());
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.listener.compose_audio_ready_listener.1", event.getTaskId()),
                    ex);
        }
    }

    private void handleBatch(String batchId) {
        try {
            batchParentSubmissionGuard.execute("voiceover:" + batchId, () -> {
                handleBatchLocked(batchId);
                return Boolean.TRUE;
            });
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.compose.listener.compose_audio_ready_listener.2", batchId), ex);
        }
    }

    private void handleBatchLocked(String batchId) {
        List<RightHandAudioRecord> records = listBatchRecords(batchId);
        if (CollectionUtil.isEmpty(records)) {
            return;
        }
        RightHandMediaTask persistedComposeTask = findPersistedComposeTask(batchId);
        if (Objects.nonNull(persistedComposeTask)) {
            try {
                composeBatchStore.markTriggered(batchId);
            } catch (Exception markerEx) {
                log.warn(Messages.get(
                        "log.application_core.compose.listener.compose_audio_ready_listener.3",
                        batchId,
                        markerEx.getMessage()));
            }
            if (MediaTaskStatus.FAILED.name().equals(persistedComposeTask.getStatus())) {
                persistBatchFailed(batchId, "合成失败");
                markFailedBestEffort(batchId);
                composeBatchSlotCoordinator.releaseVoiceover(batchId);
            }
            return;
        }
        boolean anyFailed =
                records.stream().anyMatch(r -> MediaTaskStatus.FAILED.name().equals(r.getStatus()));
        if (anyFailed) {
            markFailedBestEffort(batchId);
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
            log.info(Messages.get("log.application_core.compose.listener.compose_audio_ready_listener.4", batchId));
            return;
        }
        boolean allSucceeded =
                records.stream().allMatch(r -> MediaTaskStatus.SUCCEEDED.name().equals(r.getStatus()));
        if (!allSucceeded) {
            return;
        }
        try {
            ComposePendingContext context = composeBatchStore.getContext(batchId);
            if (Objects.isNull(context) || CollectionUtil.isEmpty(context.getItems())) {
                persistBatchFailed(batchId, "合成上下文缺失");
                markFailedBestEffort(batchId);
                composeBatchSlotCoordinator.releaseVoiceover(batchId);
                log.error(
                        Messages.get("log.application_core.compose.listener.compose_audio_ready_listener.5", batchId));
                return;
            }
            ComposeCommand command = buildCommand(context, records);
            try {
                composeBatchStore.markTriggered(batchId);
            } catch (Exception markerEx) {
                log.warn(Messages.get(
                        "log.application_core.compose.listener.compose_audio_ready_listener.6",
                        batchId,
                        markerEx.getMessage()));
            }
            coreComposeService.compose(command);
            try {
                composeBatchStore.clearContext(batchId);
            } catch (Exception clearEx) {
                log.warn(Messages.get(
                        "log.application_core.compose.listener.compose_audio_ready_listener.7",
                        batchId,
                        clearEx.getMessage()));
            }
            log.info(Messages.get(
                    "log.application_core.compose.listener.compose_audio_ready_listener.8",
                    batchId,
                    command.getGroups().size()));
        } catch (Exception ex) {
            RightHandMediaTask acceptedComposeTask = findPersistedComposeTask(batchId);
            if (Objects.nonNull(acceptedComposeTask)) {
                log.warn(Messages.get(
                        "log.application_core.compose.listener.compose_audio_ready_listener.9",
                        batchId,
                        acceptedComposeTask.getId(),
                        acceptedComposeTask.getStatus()));
                return;
            }
            persistBatchFailed(batchId, "合成失败");
            markFailedBestEffort(batchId);
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
            log.error(
                    Messages.get("log.application_core.compose.listener.compose_audio_ready_listener.10", batchId), ex);
        }
    }

    private void markFailedBestEffort(String batchId) {
        try {
            composeBatchStore.markFailed(batchId);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_audio_ready_listener.11", batchId, ex.getMessage()));
        }
    }

    private List<RightHandAudioRecord> listBatchRecords(String batchId) {
        LambdaQueryWrapper<RightHandAudioRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                RightHandAudioRecord::getId,
                RightHandAudioRecord::getStoryboardId,
                RightHandAudioRecord::getStatus,
                RightHandAudioRecord::getAudioUrl,
                RightHandAudioRecord::getDurationMs);
        wrapper.eq(RightHandAudioRecord::getComposeBatchId, batchId);
        wrapper.orderByAsc(RightHandAudioRecord::getId);
        return rightHandAudioRecordMapper.selectList(wrapper);
    }

    private RightHandMediaTask findPersistedComposeTask(String batchId) {
        LambdaQueryWrapper<RightHandMediaTask> query = new LambdaQueryWrapper<>();
        query.select(RightHandMediaTask::getId, RightHandMediaTask::getStatus, RightHandMediaTask::getOssUrl);
        query.eq(RightHandMediaTask::getComposeBatchId, batchId);
        query.eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE);
        query.orderByDesc(RightHandMediaTask::getId);
        query.last("LIMIT 1");
        return rightHandMediaTaskMapper.selectList(query).stream().findFirst().orElse(null);
    }

    private void persistBatchFailed(String batchId, String errorMessage) {
        LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandAudioRecord::getComposeBatchId, batchId);
        update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
        update.set(RightHandAudioRecord::getErrorMessage, errorMessage);
        update.set(RightHandAudioRecord::getUpdateTime, new Date());
        rightHandAudioRecordMapper.update(null, update);
    }

    private ComposeCommand buildCommand(ComposePendingContext context, List<RightHandAudioRecord> records) {
        Map<Long, RightHandAudioRecord> recordById = new HashMap<>();
        for (RightHandAudioRecord r : records) {
            recordById.put(r.getId(), r);
        }
        List<ComposeGroup> groups = new ArrayList<>();
        for (ComposePendingContext.Item item : context.getItems()) {
            ComposeGroup group = new ComposeGroup();
            List<String> videoUrls = new ArrayList<>();
            videoUrls.add(item.getVideoUrl());
            group.setVideoUrls(videoUrls);
            List<Double> videoDurations = new ArrayList<>();
            videoDurations.add(item.getVideoDuration());
            group.setVideoDurations(videoDurations);
            if (Objects.nonNull(item.getAudioRecordId())) {
                RightHandAudioRecord record = recordById.get(item.getAudioRecordId());
                if (Objects.nonNull(record) && StrUtil.isNotBlank(record.getAudioUrl())) {
                    String fullAudioUrl = mediaUrlResolver.toFullUrl(record.getAudioUrl());
                    List<String> audioUrls = new ArrayList<>();
                    audioUrls.add(fullAudioUrl);
                    group.setAudioUrls(audioUrls);
                    List<Double> audioDurations = new ArrayList<>();
                    Integer durationMs = resolveDurationMs(record, fullAudioUrl);
                    audioDurations.add(Objects.isNull(durationMs) ? null : durationMs / MS_PER_SECOND);
                    group.setAudioDurations(audioDurations);
                }
            }
            groups.add(group);
        }

        ComposeCommand command = new ComposeCommand();
        command.setGroups(groups);
        command.setUserId(context.getUserId());
        command.setProjectId(context.getProjectId());
        command.setEpisodeId(context.getEpisodeId());
        command.setResolution(context.getResolution());
        command.setAlignStrategy(context.getAlignStrategy());
        command.setComposeBatchId(context.getComposeBatchId());
        command.setCallbackCategory(ComposeConstants.CALLBACK_GEN_RECORD);
        command.setCallbackRecordId(resolveFirstStoryboardId(records));
        return command;
    }

    private Long resolveFirstStoryboardId(List<RightHandAudioRecord> records) {
        if (CollectionUtil.isEmpty(records)) {
            return null;
        }
        for (RightHandAudioRecord record : records) {
            if (Objects.nonNull(record) && Objects.nonNull(record.getStoryboardId())) {
                return record.getStoryboardId();
            }
        }
        return null;
    }

    private Integer resolveDurationMs(RightHandAudioRecord record, String fullAudioUrl) {
        if (Objects.nonNull(record.getDurationMs()) && record.getDurationMs() > 0) {
            return record.getDurationMs();
        }
        Integer probed = AudioDurationProber.probeDurationMs(fullAudioUrl);
        if (Objects.isNull(probed) || probed <= 0) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_audio_ready_listener.12", record.getId()));
            return null;
        }
        try {
            LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandAudioRecord::getId, record.getId());
            update.set(RightHandAudioRecord::getDurationMs, probed);
            update.set(RightHandAudioRecord::getUpdateTime, new Date());
            rightHandAudioRecordMapper.update(null, update);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.listener.compose_audio_ready_listener.13",
                    record.getId(),
                    ex.getMessage()));
        }
        log.info(Messages.get(
                "log.application_core.compose.listener.compose_audio_ready_listener.14", record.getId(), probed));
        return probed;
    }
}
