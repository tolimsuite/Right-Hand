package cn.tolim.righthand.application.core.generation.service;

import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import java.util.function.Supplier;

public interface GenerationTargetBindingService {
    MediaTaskResponse submitNode(
            GenerationRequests.Base request,
            Long userId,
            String mediaType,
            String requestHash,
            String callId,
            Supplier<MediaTaskResponse> submitter);

    MediaTaskResponse visibleNodeTask(Long workspaceId, Long taskId, Long userId);

    MediaTaskResponse streamNode(
            GenerationRequests.Base request,
            Long userId,
            String mediaType,
            String requestHash,
            String callId,
            StreamStarter streamStarter);

    @FunctionalInterface
    interface StreamStarter {
        void start(java.util.function.Consumer<MediaTaskResponse> onPrepared);
    }
}
