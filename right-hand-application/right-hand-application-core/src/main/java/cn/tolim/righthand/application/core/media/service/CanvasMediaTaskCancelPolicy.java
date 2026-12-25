package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.DispatchMode;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import java.util.Objects;
import java.util.Set;

public final class CanvasMediaTaskCancelPolicy {
    private static final Set<String> HEART_ASYNC_MEDIA_TYPES =
            Set.of(MediaType.IMAGE.name(), MediaType.VIDEO.name(), MediaType.AUDIO.name());

    private CanvasMediaTaskCancelPolicy() {}

    public static boolean isHeartAsyncCancelable(RightHandMediaTask task) {
        return task != null
                && "canvas_node".equals(task.getBizTaskType())
                && DispatchMode.HEART_ASYNC.name().equals(task.getDispatchMode())
                && (MediaTaskStatus.PENDING.name().equals(task.getStatus())
                        || MediaTaskStatus.RUNNING.name().equals(task.getStatus()))
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && HEART_ASYNC_MEDIA_TYPES.contains(task.getMediaType());
    }

    public static boolean canUserCancel(
            RightHandMediaTask task, Long actorUserId, Long viewerUserId, boolean protectionPending) {
        if (task == null
                || protectionPending
                || viewerUserId == null
                || actorUserId == null
                || !Objects.equals(actorUserId, viewerUserId)) return false;
        boolean localQueued = MediaTaskStatus.QUEUED.name().equals(task.getStatus())
                && StrUtil.isBlank(task.getProviderTaskId())
                && task.getUpstreamAcceptTime() == null
                && (MediaType.IMAGE.name().equals(task.getMediaType())
                        || MediaType.VIDEO.name().equals(task.getMediaType()));
        boolean heartAccepted = isHeartAsyncCancelable(task) && Objects.equals(task.getUserId(), viewerUserId);
        return localQueued || heartAccepted;
    }
}
