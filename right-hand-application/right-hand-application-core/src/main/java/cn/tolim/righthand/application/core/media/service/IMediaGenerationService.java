package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.dto.MediaBatchGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaBatchGenerateResponse;
import cn.tolim.righthand.application.core.media.dto.MediaBatchProgressRequest;
import cn.tolim.righthand.application.core.media.dto.MediaBatchProgressResponse;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskListItem;
import cn.tolim.righthand.application.core.media.dto.MediaTaskListRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;

public interface IMediaGenerationService {

    MediaTaskResponse generateImage(MediaImageGenerateRequest request);

    MediaTaskResponse submitImage(MediaImageGenerateRequest request);

    MediaTaskResponse generateVideo(MediaVideoGenerateRequest request);

    MediaTaskResponse submitVideo(MediaVideoGenerateRequest request);

    MediaTaskResponse generateAudio(cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request);

    MediaTaskResponse generateOperatorAudio(
            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request, Long adminId);

    void submitComposeTaskAsync(Long taskId);

    MediaTaskResponse generateText(MediaTextGenerateRequest request);

    MediaTaskResponse submitText(MediaTextGenerateRequest request);

    MediaTaskResponse submitText(MediaTextGenerateRequest request, java.util.function.LongConsumer onPrepared);

    void generateTextStream(MediaTextGenerateRequest request, MediaTextStreamSink sink);

    MediaTaskResponse cancelTextTask(Long taskId, Long userId);

    MediaTaskResponse queryTask(Long taskId, boolean pollRemote);

    MediaTaskResponse queryTaskByOwner(Long taskId, Long ownerUserId);

    MediaTaskResponse queryTaskLocal(Long taskId);

    MediaTaskResponse queryTaskRefresh(Long taskId);

    MediaBatchGenerateResponse batchGenerate(MediaBatchGenerateRequest request);

    MediaBatchProgressResponse queryBatchProgress(MediaBatchProgressRequest request);

    int compensateProcessingTasks(int batchSize);

    int drainQueuedCompensate(int batchSize);

    int cancelQueuedVideoTasksForParent(Long parentTaskId, Long userId);

    int compensateOssPersistence(int batchSize);

    boolean ensureOssPersisted(Long taskId);

    java.util.List<MediaTaskListItem> listUserTasks(MediaTaskListRequest request, Long userId);
}
