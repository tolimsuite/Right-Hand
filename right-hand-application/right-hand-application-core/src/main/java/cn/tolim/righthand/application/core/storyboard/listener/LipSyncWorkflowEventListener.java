package cn.tolim.righthand.application.core.storyboard.listener;

import cn.tolim.righthand.application.core.media.event.MediaParentReconcileEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardLipSyncService;
import jakarta.annotation.Resource;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LipSyncWorkflowEventListener {

    private static final String TASK_TYPE_LIP_SYNC_BATCH = "storyboard_lip_sync_generate";
    private static final String TASK_TYPE_LIP_SYNC_SINGLE = "storyboard_lip_sync_single";

    @Resource
    private IStoryboardLipSyncService storyboardLipSyncService;

    @EventListener
    @Order(300)
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        if (Objects.nonNull(event)) {
            advanceSafely(event.getTaskId());
        }
    }

    @EventListener
    @Order(300)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.nonNull(event)) {
            advanceSafely(event.getTaskId());
        }
    }

    @EventListener
    @Order(300)
    public void onParentReconcile(MediaParentReconcileEvent event) {
        if (Objects.isNull(event)
                || Objects.isNull(event.getParentTaskId())
                || !isLipSyncTaskType(event.getTaskType())) {
            return;
        }
        try {
            storyboardLipSyncService.reconcileParentTask(event.getParentTaskId());
        } catch (BatchTaskExecutionRejectedException ignored) {
            log.debug("对口型任务周期已结束，忽略迟到事件");
        } catch (Exception ex) {
            log.error("对口型父任务对账异常, taskId={}", event.getParentTaskId(), ex);
        }
    }

    private void advanceSafely(Long mediaTaskId) {
        if (Objects.isNull(mediaTaskId)) {
            return;
        }
        try {
            storyboardLipSyncService.onChildMediaTaskChanged(mediaTaskId);
        } catch (BatchTaskExecutionRejectedException ignored) {
            log.debug("对口型任务周期已结束，忽略迟到事件");
        } catch (Exception ex) {
            log.error("对口型子任务事件推进异常, mediaTaskId={}", mediaTaskId, ex);
        }
    }

    private boolean isLipSyncTaskType(String taskType) {
        return TASK_TYPE_LIP_SYNC_BATCH.equals(taskType) || TASK_TYPE_LIP_SYNC_SINGLE.equals(taskType);
    }
}
