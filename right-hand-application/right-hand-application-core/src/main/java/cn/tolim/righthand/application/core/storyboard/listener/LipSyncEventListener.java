package cn.tolim.righthand.application.core.storyboard.listener;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LipSyncEventListener {

    private static final String BIZ_TASK_TYPE_LIP_SYNC = "lip_sync_record";
    private static final int LIP_SYNC_ENABLED = 1;
    private static final int GEN_STATUS_SUCCESS = 1;
    private static final String DEL_FLAG_NORMAL = "0";
    private static final int SELECTED_NO = 0;

    @Resource
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Resource
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Resource
    private RightHandGenRecordMapper rightHandGenRecordMapper;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @EventListener
    @Order(220)
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mediaTask = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isLipSyncBizTask(mediaTask)) {
            return;
        }
        if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.1",
                    mediaTask.getBizTaskId(),
                    mediaTask.getId()));
            return;
        }
        if (!MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())) {
            return;
        }
        if (StrUtil.isBlank(mediaTask.getOssUrl())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.2",
                    mediaTask.getBizTaskId(),
                    mediaTask.getId()));
            return;
        }
        fillSyncVideoUrl(mediaTask);
    }

    @EventListener
    @Order(220)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mediaTask = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isLipSyncBizTask(mediaTask)) {
            return;
        }
        if (StrUtil.isBlank(mediaTask.getOssUrl())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.3", mediaTask.getId()));
            return;
        }
        fillSyncVideoUrl(mediaTask);
    }

    private void fillSyncVideoUrl(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask.getParentTaskId())) {
            fillSyncVideoUrlGuarded(mediaTask);
            return;
        }
        try {
            batchParentSubmissionGuard.executeManagedBusinessCommit(
                    mediaTask.getParentTaskId(), extractParentExecutionTrace(mediaTask), () -> {
                        fillSyncVideoUrlGuarded(mediaTask);
                        return null;
                    });
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.4",
                    mediaTask.getId(),
                    mediaTask.getParentTaskId()));
        }
    }

    private void fillSyncVideoUrlGuarded(RightHandMediaTask mediaTask) {
        boolean updated;
        try {
            LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandAudioRecord::getId, mediaTask.getBizTaskId());
            update.and(w -> w.isNull(RightHandAudioRecord::getSyncMediaTaskId)
                    .or()
                    .eq(RightHandAudioRecord::getSyncMediaTaskId, mediaTask.getId()));
            update.set(RightHandAudioRecord::getSyncVideoUrl, mediaTask.getOssUrl());
            update.set(RightHandAudioRecord::getEnableLipSync, LIP_SYNC_ENABLED);
            update.set(RightHandAudioRecord::getSyncMediaTaskId, mediaTask.getId());
            update.set(RightHandAudioRecord::getUpdateTime, DateUtils.getNowDate());
            updated = rightHandAudioRecordService.update(update);
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.5",
                    updated
                            ? Messages.get("error.application_core.storyboard.listener.lip_sync_event_listener.1")
                            : Messages.get("error.application_core.storyboard.listener.lip_sync_event_listener.2"),
                    mediaTask.getBizTaskId(),
                    mediaTask.getId()));
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.listener.lip_sync_event_listener.6",
                            mediaTask.getBizTaskId(),
                            mediaTask.getId()),
                    ex);
            return;
        }
        if (updated) {
            writeLipSyncGenRecord(mediaTask);
        }
    }

    private String extractParentExecutionTrace(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask) || StrUtil.isBlank(mediaTask.getRequestJson())) {
            return null;
        }
        try {
            com.alibaba.fastjson2.JSONObject request =
                    com.alibaba.fastjson2.JSON.parseObject(mediaTask.getRequestJson());
            com.alibaba.fastjson2.JSONObject options = request.getJSONObject("options");
            return Objects.isNull(options) ? null : options.getString("parentExecutionTraceId");
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.7", mediaTask.getId()));
            return null;
        }
    }

    private void writeLipSyncGenRecord(RightHandMediaTask mediaTask) {
        try {
            RightHandAudioRecord audioRecord = rightHandAudioRecordService
                    .list(new LambdaQueryWrapper<RightHandAudioRecord>()
                            .select(
                                    RightHandAudioRecord::getId, RightHandAudioRecord::getStoryboardId,
                                    RightHandAudioRecord::getProjectId, RightHandAudioRecord::getEpisodeId)
                            .eq(RightHandAudioRecord::getId, mediaTask.getBizTaskId())
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(audioRecord) || Objects.isNull(audioRecord.getStoryboardId())) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.listener.lip_sync_event_listener.8",
                        mediaTask.getBizTaskId(),
                        mediaTask.getId()));
                return;
            }
            Long existed = rightHandGenRecordMapper.selectCount(new LambdaQueryWrapper<RightHandGenRecord>()
                    .eq(RightHandGenRecord::getStoryboardId, audioRecord.getStoryboardId())
                    .eq(RightHandGenRecord::getGenType, GenTypeEnum.COMPOSE.getValue())
                    .eq(RightHandGenRecord::getFileUrl, mediaTask.getOssUrl())
                    .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
            if (Objects.nonNull(existed) && existed > 0) {
                return;
            }
            RightHandGenRecord record = new RightHandGenRecord();
            record.setUserId(mediaTask.getUserId());
            record.setProjectId(
                    Objects.nonNull(mediaTask.getProjectId()) ? mediaTask.getProjectId() : audioRecord.getProjectId());
            record.setEpisodeId(
                    Objects.nonNull(mediaTask.getEpisodeId()) ? mediaTask.getEpisodeId() : audioRecord.getEpisodeId());
            record.setStoryboardId(audioRecord.getStoryboardId());
            record.setGenType(GenTypeEnum.COMPOSE.getValue());
            record.setFileUrl(mediaTask.getOssUrl());
            record.setTaskId(mediaTask.getProviderTaskId());
            record.setStatus(GEN_STATUS_SUCCESS);
            record.setVideoDuration(mediaTask.getOutputDurationSeconds());
            record.setIsSelected(SELECTED_NO);
            record.setDelFlag(DEL_FLAG_NORMAL);
            record.setCreateTime(new Date());
            record.setCreateBy(Objects.isNull(mediaTask.getUserId()) ? "" : String.valueOf(mediaTask.getUserId()));
            rightHandGenRecordMapper.insert(record);
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.lip_sync_event_listener.9",
                    record.getId(),
                    audioRecord.getStoryboardId(),
                    mediaTask.getId()));
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.listener.lip_sync_event_listener.10",
                            mediaTask.getBizTaskId(),
                            mediaTask.getId()),
                    ex);
        }
    }

    private boolean isLipSyncBizTask(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask)) {
            return false;
        }
        if (!Objects.equals(MediaType.VIDEO.name(), mediaTask.getMediaType())) {
            return false;
        }
        if (!BIZ_TASK_TYPE_LIP_SYNC.equals(mediaTask.getBizTaskType()) || Objects.isNull(mediaTask.getBizTaskId())) {
            return false;
        }
        return true;
    }
}
