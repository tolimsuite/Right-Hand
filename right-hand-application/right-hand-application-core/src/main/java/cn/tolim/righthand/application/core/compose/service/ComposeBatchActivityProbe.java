package cn.tolim.righthand.application.core.compose.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExternalActivityProbe;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ComposeBatchActivityProbe implements BatchTaskExternalActivityProbe {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String LEGACY_BATCH_PREFIX = "cb_";
    private static final List<String> MEDIA_TERMINAL_STATUSES =
            List.of(MediaTaskStatus.SUCCEEDED.name(), MediaTaskStatus.FAILED.name());

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;
    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    @Override
    public boolean supports(String logicalType) {
        return Objects.equals(BatchTaskLogicalType.STORYBOARD_AUDIO_GENERATE, logicalType)
                || Objects.equals(BatchTaskLogicalType.EPISODE_EXPORT, logicalType);
    }

    @Override
    public boolean hasActiveTask(Long projectId, Long episodeId, String logicalType) {
        if (Objects.equals(BatchTaskLogicalType.STORYBOARD_AUDIO_GENERATE, logicalType)) {
            return hasActiveVoiceover(projectId, episodeId);
        }
        return Objects.equals(BatchTaskLogicalType.EPISODE_EXPORT, logicalType)
                && hasActiveExport(projectId, episodeId);
    }

    public boolean hasActiveVoiceover(Long projectId, Long episodeId) {
        Long activeAudioRecords = rightHandAudioRecordMapper.selectCount(Wrappers.<RightHandAudioRecord>lambdaQuery()
                .eq(RightHandAudioRecord::getProjectId, projectId)
                .eq(RightHandAudioRecord::getEpisodeId, episodeId)
                .likeRight(RightHandAudioRecord::getComposeBatchId, LEGACY_BATCH_PREFIX)
                .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                .and(wrapper -> wrapper.isNull(RightHandAudioRecord::getStatus)
                        .or()
                        .notIn(RightHandAudioRecord::getStatus, MEDIA_TERMINAL_STATUSES)));
        if (activeAudioRecords != null && activeAudioRecords > 0) {
            return true;
        }

        QueryWrapper<RightHandAudioRecord> succeededBatchQuery = new QueryWrapper<>();
        succeededBatchQuery
                .select("compose_batch_id")
                .eq("project_id", projectId)
                .eq("episode_id", episodeId)
                .likeRight("compose_batch_id", LEGACY_BATCH_PREFIX)
                .eq("del_flag", DEL_FLAG_NORMAL)
                .groupBy("compose_batch_id")
                .having(
                        "SUM(CASE WHEN status IS NULL OR status <> {0} THEN 1 ELSE 0 END) = 0",
                        MediaTaskStatus.SUCCEEDED.name());
        List<String> succeededBatchIds = rightHandAudioRecordMapper.selectObjs(succeededBatchQuery).stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();
        if (succeededBatchIds.isEmpty()) {
            return false;
        }
        List<RightHandMediaTask> composeTasks =
                rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(
                                RightHandMediaTask::getId, RightHandMediaTask::getComposeBatchId,
                                RightHandMediaTask::getStatus, RightHandMediaTask::getOssUrl)
                        .in(RightHandMediaTask::getComposeBatchId, succeededBatchIds)
                        .eq(RightHandMediaTask::getProjectId, projectId)
                        .eq(RightHandMediaTask::getEpisodeId, episodeId)
                        .eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE)
                        .orderByDesc(RightHandMediaTask::getId));
        Map<String, RightHandMediaTask> latestComposeByBatch = new LinkedHashMap<>();
        for (RightHandMediaTask composeTask : composeTasks) {
            latestComposeByBatch.putIfAbsent(composeTask.getComposeBatchId(), composeTask);
        }
        for (String batchId : succeededBatchIds) {
            RightHandMediaTask composeTask = latestComposeByBatch.get(batchId);
            if (composeTask == null
                    || composeTask.getStatus() == null
                    || composeTask.getStatus().isBlank()
                    || !MEDIA_TERMINAL_STATUSES.contains(composeTask.getStatus())) {
                return true;
            }
            if (MediaTaskStatus.SUCCEEDED.name().equals(composeTask.getStatus())
                    && StrUtil.isBlank(composeTask.getOssUrl())) {
                return true;
            }
        }
        return false;
    }

    public boolean hasActiveExport(Long projectId, Long episodeId) {
        Long active = rightHandEpisodeEditorMapper.selectCount(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                .eq(RightHandEpisodeEditor::getProjectId, projectId)
                .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                .eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING)
                .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL));
        return active != null && active > 0;
    }
}
