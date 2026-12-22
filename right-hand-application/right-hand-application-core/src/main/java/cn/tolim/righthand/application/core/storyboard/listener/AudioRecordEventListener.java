package cn.tolim.righthand.application.core.storyboard.listener;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AudioRecordEventListener {

    private static final String BIZ_TASK_TYPE_AUDIO = "audio_record";
    private static final String ERR_MSG_FAILED = "配音失败";
    private static final int ASSET_TITLE_MAX_LEN = 80;
    private static final int ASSET_SOURCE_AI = 1;
    private static final int MS_PER_SECOND = 1000;

    @Resource
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Resource
    private RightHandMediaResultMapper rightHandMediaResultMapper;

    @Resource
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Resource
    private IRightHandAudioAssetService rightHandAudioAssetService;

    @Resource
    private IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @EventListener
    @Order(200)
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mediaTask = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isAudioBizTask(mediaTask)) {
            return;
        }

        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getById(mediaTask.getBizTaskId());
        if (Objects.isNull(audioRecord)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.1",
                    mediaTask.getBizTaskId()));
            return;
        }
        executeBusinessEventGuard(
                mediaTask, audioRecord, () -> handleMediaTaskCompleted(mediaTask, audioRecord.getId()));
    }

    private void handleMediaTaskCompleted(RightHandMediaTask mediaTask, Long audioRecordId) {
        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getById(audioRecordId);
        if (Objects.isNull(audioRecord)) {
            return;
        }
        if (isCancelledComposeVoiceover(audioRecord)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.2",
                    audioRecord.getId(),
                    mediaTask.getId()));
            return;
        }

        LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandAudioRecord::getId, audioRecord.getId());
        excludePersistedComposeCancellation(update, audioRecord);
        update.set(RightHandAudioRecord::getUpdateTime, DateUtils.getNowDate());
        update.set(RightHandAudioRecord::getTtsMediaTaskId, mediaTask.getId());

        if (MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())) {
            if (StrUtil.isBlank(mediaTask.getOssUrl())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.listener.audio_record_event_listener.3",
                        audioRecord.getId(),
                        mediaTask.getId()));
                try {
                    if (!rightHandAudioRecordService.update(update)) {
                        log.info(Messages.get(
                                "log.application_core.storyboard.listener.audio_record_event_listener.4",
                                audioRecord.getId(),
                                mediaTask.getId()));
                    }
                } catch (Exception ex) {
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.listener.audio_record_event_listener.5",
                                    audioRecord.getId()),
                            ex);
                }
                return;
            }
            update.set(RightHandAudioRecord::getAudioUrl, mediaTask.getOssUrl());
            update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.SUCCEEDED.name());
            update.set(RightHandAudioRecord::getErrorMessage, null);
            applyDurationMs(update, audioRecord, mediaTask);
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.6",
                    audioRecord.getId(),
                    StrUtil.length(mediaTask.getOssUrl())));

            try {
                if (!rightHandAudioRecordService.update(update)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.listener.audio_record_event_listener.7",
                            audioRecord.getId(),
                            mediaTask.getId()));
                    return;
                }
            } catch (Exception ex) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.listener.audio_record_event_listener.8",
                                audioRecord.getId()),
                        ex);
                return;
            }
            upsertAudioAsset(audioRecord, mediaTask);
            return;
        }

        if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
            update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
            update.set(RightHandAudioRecord::getErrorMessage, ERR_MSG_FAILED);
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.9",
                    audioRecord.getId(),
                    mediaTask.getStatus()));
            try {
                rightHandAudioRecordService.update(update);
            } catch (Exception ex) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.listener.audio_record_event_listener.8",
                                audioRecord.getId()),
                        ex);
            }
        }
    }

    @EventListener
    @Order(200)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mediaTask = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isAudioBizTask(mediaTask)) {
            return;
        }
        if (StrUtil.isBlank(mediaTask.getOssUrl())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.10", mediaTask.getId()));
            return;
        }
        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getById(mediaTask.getBizTaskId());
        if (Objects.isNull(audioRecord)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.11",
                    mediaTask.getBizTaskId()));
            return;
        }
        executeBusinessEventGuard(
                mediaTask, audioRecord, () -> handleMediaTaskOssPersisted(mediaTask, audioRecord.getId()));
    }

    private void handleMediaTaskOssPersisted(RightHandMediaTask mediaTask, Long audioRecordId) {
        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getById(audioRecordId);
        if (Objects.isNull(audioRecord)) {
            return;
        }
        if (isCancelledComposeVoiceover(audioRecord)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.12",
                    audioRecord.getId(),
                    mediaTask.getId()));
            return;
        }

        LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandAudioRecord::getId, audioRecord.getId());
        excludePersistedComposeCancellation(update, audioRecord);
        update.set(RightHandAudioRecord::getUpdateTime, DateUtils.getNowDate());
        update.set(RightHandAudioRecord::getTtsMediaTaskId, mediaTask.getId());
        update.set(RightHandAudioRecord::getAudioUrl, mediaTask.getOssUrl());
        update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.SUCCEEDED.name());
        update.set(RightHandAudioRecord::getErrorMessage, null);
        applyDurationMs(update, audioRecord, mediaTask);

        try {
            if (!rightHandAudioRecordService.update(update)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.listener.audio_record_event_listener.13",
                        audioRecord.getId(),
                        mediaTask.getId()));
                return;
            }
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.14",
                    audioRecord.getId(),
                    mediaTask.getId()));
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.listener.audio_record_event_listener.15",
                            audioRecord.getId()),
                    ex);
            return;
        }
        upsertAudioAsset(audioRecord, mediaTask);
    }

    private void executeBusinessEventGuard(
            RightHandMediaTask mediaTask, RightHandAudioRecord audioRecord, Runnable action) {
        if (StrUtil.startWith(audioRecord.getComposeBatchId(), "cb_")) {
            batchParentSubmissionGuard.execute("voiceover:" + audioRecord.getComposeBatchId(), () -> {
                action.run();
                return null;
            });
            return;
        }
        if (Objects.isNull(mediaTask.getParentTaskId())) {
            action.run();
            return;
        }
        String executionTraceId = extractParentExecutionTrace(mediaTask);
        try {
            batchParentSubmissionGuard.executeManagedBusinessCommit(
                    mediaTask.getParentTaskId(), executionTraceId, () -> {
                        action.run();
                        return null;
                    });
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.16",
                    mediaTask.getId(),
                    mediaTask.getParentTaskId()));
        }
    }

    private String extractParentExecutionTrace(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask) || StrUtil.isBlank(mediaTask.getRequestJson())) {
            return null;
        }
        try {
            cn.hutool.json.JSONObject request = JSONUtil.parseObj(mediaTask.getRequestJson());
            cn.hutool.json.JSONObject options = request.getJSONObject("options");
            return Objects.isNull(options) ? null : options.getStr("parentExecutionTraceId");
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.17", mediaTask.getId()));
            return null;
        }
    }

    private boolean isCancelledComposeVoiceover(RightHandAudioRecord audioRecord) {
        return StrUtil.startWith(audioRecord.getComposeBatchId(), "cb_")
                && MediaTaskStatus.FAILED.name().equals(audioRecord.getStatus())
                && "用户取消".equals(audioRecord.getErrorMessage());
    }

    private void excludePersistedComposeCancellation(
            LambdaUpdateWrapper<RightHandAudioRecord> update, RightHandAudioRecord audioRecord) {
        if (!StrUtil.startWith(audioRecord.getComposeBatchId(), "cb_")) {
            return;
        }
        update.and(wrapper -> wrapper.isNull(RightHandAudioRecord::getStatus)
                .or()
                .ne(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name())
                .or()
                .isNull(RightHandAudioRecord::getErrorMessage)
                .or()
                .ne(RightHandAudioRecord::getErrorMessage, "用户取消"));
    }

    private void upsertAudioAsset(RightHandAudioRecord audioRecord, RightHandMediaTask mediaTask) {
        if (Objects.isNull(audioRecord) || Objects.isNull(audioRecord.getId())) {
            return;
        }
        if (StrUtil.isBlank(mediaTask.getOssUrl())) {
            return;
        }
        try {
            RightHandAudioAsset existing = rightHandAudioAssetService.selectByAudioRecordId(audioRecord.getId());
            if (Objects.nonNull(existing)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.listener.audio_record_event_listener.18",
                        audioRecord.getId(),
                        existing.getId()));
                return;
            }

            RightHandAudioAsset asset = new RightHandAudioAsset();
            asset.setUserId(audioRecord.getUserId());
            asset.setProjectId(mediaTask.getProjectId());
            asset.setEpisodeId(mediaTask.getEpisodeId());
            asset.setStoryboardId(audioRecord.getStoryboardId());
            asset.setAudioRecordId(audioRecord.getId());
            asset.setMediaTaskId(mediaTask.getId());
            asset.setAudioUrl(mediaTask.getOssUrl());
            asset.setTtsText(audioRecord.getTtsText());
            asset.setVoiceLibraryId(audioRecord.getVoiceLibraryId());
            asset.setVoiceModelId(audioRecord.getVoiceModelId());
            asset.setVoiceCode(audioRecord.getTimbreCode());
            asset.setVoiceName(resolveVoiceName(audioRecord.getVoiceLibraryId()));
            asset.setAudioSource(
                    Objects.isNull(audioRecord.getAudioSource()) ? ASSET_SOURCE_AI : audioRecord.getAudioSource());
            asset.setAssetTitle(buildAssetTitle(audioRecord.getTtsText()));
            applyRequestSnapshot(asset, mediaTask);
            applyResultSnapshot(asset, mediaTask.getId());
            asset.setDelFlag("0");

            Date now = DateUtils.getNowDate();
            String operator = Objects.isNull(audioRecord.getUserId()) ? "" : String.valueOf(audioRecord.getUserId());
            asset.setCreateBy(operator);
            asset.setCreateTime(now);
            asset.setUpdateBy(operator);
            asset.setUpdateTime(now);

            int rows = rightHandAudioAssetService.insertRightHandAudioAsset(asset);
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.19",
                    audioRecord.getId(),
                    asset.getId(),
                    rows));
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.20",
                    audioRecord.getId(),
                    ex.getMessage()));
        }
    }

    private void applyRequestSnapshot(RightHandAudioAsset asset, RightHandMediaTask mediaTask) {
        String requestJson = mediaTask.getRequestJson();
        MediaAudioGenerateRequest req = null;
        if (StrUtil.isNotBlank(requestJson)) {
            try {
                req = JSONUtil.toBean(requestJson, MediaAudioGenerateRequest.class);
            } catch (Exception ex) {
                log.info(Messages.get(
                        "log.application_core.storyboard.listener.audio_record_event_listener.21",
                        mediaTask.getId(),
                        ex.getMessage()));
            }
        }
        if (Objects.nonNull(req)) {
            asset.setEmotion(req.getEmotion());
            asset.setSpeechRate(req.getSpeechRate());
            asset.setLoudnessRate(req.getLoudnessRate());
            asset.setPitch(req.getPitch());
            asset.setSampleRate(req.getSampleRate());
            if (StrUtil.isNotBlank(req.getAudioFormat())) {
                asset.setAudioFormat(normalizeAudioFormat(req.getAudioFormat()));
            }
        }
        if (StrUtil.isBlank(asset.getAudioFormat())) {
            asset.setAudioFormat(deriveAudioFormat(mediaTask.getOssUrl()));
        }
    }

    private void applyResultSnapshot(RightHandAudioAsset asset, Long mediaTaskId) {
        if (Objects.isNull(mediaTaskId)) {
            return;
        }
        try {
            LambdaQueryWrapper<RightHandMediaResult> wrapper = Wrappers.lambdaQuery();
            wrapper.select(
                    RightHandMediaResult::getId, RightHandMediaResult::getTaskId, RightHandMediaResult::getFileSize);
            wrapper.eq(RightHandMediaResult::getTaskId, mediaTaskId);
            wrapper.last("LIMIT 1");
            RightHandMediaResult result = rightHandMediaResultMapper.selectList(wrapper).stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(result)) {
                asset.setFileSize(result.getFileSize());
            }
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.22",
                    mediaTaskId,
                    ex.getMessage()));
        }
    }

    private String resolveVoiceName(Long voiceLibraryId) {
        if (Objects.isNull(voiceLibraryId) || voiceLibraryId <= 0) {
            return null;
        }
        try {
            RightHandAiVoiceLibrary voice = rightHandAiVoiceLibraryService.getById(voiceLibraryId);
            return Objects.isNull(voice) ? null : voice.getVoiceName();
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.storyboard.listener.audio_record_event_listener.23",
                    voiceLibraryId,
                    ex.getMessage()));
            return null;
        }
    }

    private String buildAssetTitle(String ttsText) {
        if (StrUtil.isBlank(ttsText)) {
            return "配音";
        }
        String trimmed = ttsText.trim();
        if (trimmed.length() <= ASSET_TITLE_MAX_LEN) {
            return trimmed;
        }
        return trimmed.substring(0, ASSET_TITLE_MAX_LEN);
    }

    private String deriveAudioFormat(String ossUrl) {
        if (StrUtil.isBlank(ossUrl)) {
            return null;
        }
        int dot = ossUrl.lastIndexOf('.');
        if (dot <= 0 || dot >= ossUrl.length() - 1) {
            return null;
        }
        String suffix = ossUrl.substring(dot + 1);
        int q = suffix.indexOf('?');
        if (q > 0) {
            suffix = suffix.substring(0, q);
        }
        String normalized = normalizeAudioFormat(suffix);
        if (StrUtil.isBlank(normalized) || normalized.length() > 8) {
            return null;
        }
        return normalized;
    }

    private String normalizeAudioFormat(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String s = raw.trim();
        if (s.startsWith(".")) {
            s = s.substring(1);
        }
        int q = s.indexOf('?');
        if (q > 0) {
            s = s.substring(0, q);
        }
        s = s.toLowerCase();
        if ("ogg_opus".equals(s) || "oggopus".equals(s)) {
            return "opus";
        }
        return s;
    }

    private void applyDurationMs(
            LambdaUpdateWrapper<RightHandAudioRecord> update,
            RightHandAudioRecord audioRecord,
            RightHandMediaTask mediaTask) {
        if (Objects.nonNull(audioRecord.getDurationMs()) && audioRecord.getDurationMs() > 0) {
            return;
        }
        if (StrUtil.isBlank(mediaTask.getOssUrl())) {
            return;
        }
        Integer probed = AudioDurationProber.probeDurationMs(mediaUrlResolver.toFullUrl(mediaTask.getOssUrl()));
        if (Objects.nonNull(probed) && probed > 0) {
            update.set(RightHandAudioRecord::getDurationMs, probed);
            return;
        }
        if (Objects.nonNull(mediaTask.getOutputDurationSeconds()) && mediaTask.getOutputDurationSeconds() > 0) {
            update.set(
                    RightHandAudioRecord::getDurationMs, (int) (mediaTask.getOutputDurationSeconds() * MS_PER_SECOND));
        }
    }

    private boolean isAudioBizTask(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask)) {
            return false;
        }
        if (!Objects.equals(MediaType.AUDIO.name(), mediaTask.getMediaType())) {
            return false;
        }
        if (!BIZ_TASK_TYPE_AUDIO.equals(mediaTask.getBizTaskType()) || Objects.isNull(mediaTask.getBizTaskId())) {
            return false;
        }
        return true;
    }
}
