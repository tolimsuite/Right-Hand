package cn.tolim.righthand.application.core.media.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import org.junit.jupiter.api.Test;

class CanvasMediaTaskCancelPolicyTest {
    @Test
    void heartAsyncPendingAndRunningMediaTasksCanBeCancelledByActor() {
        for (String mediaType : new String[] {"IMAGE", "VIDEO", "AUDIO"}) {
            for (String status : new String[] {"PENDING", "RUNNING"}) {
                RightHandMediaTask task = task(mediaType, status);
                assertTrue(CanvasMediaTaskCancelPolicy.canUserCancel(task, 7L, 7L, false));
            }
        }
    }

    @Test
    void heartAsyncTerminalOrUnacceptedTasksCannotBeCancelled() {
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(task("VIDEO", "SUCCEEDED"), 7L, 7L, false));
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(task("VIDEO", "FAILED"), 7L, 7L, false));
        RightHandMediaTask withoutHeartTask = task("VIDEO", "RUNNING");
        withoutHeartTask.setProviderTaskId(null);
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(withoutHeartTask, 7L, 7L, false));
    }

    @Test
    void onlyActingOwnerAndUnprotectedTaskCanBeCancelled() {
        RightHandMediaTask task = task("VIDEO", "RUNNING");
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(task, 7L, 8L, false));
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(task, 7L, 7L, true));
    }

    @Test
    void localQueuedUnsubmittedContractIsPreserved() {
        RightHandMediaTask queued = task("VIDEO", "QUEUED");
        queued.setDispatchMode("POLL_ONLY");
        queued.setProviderTaskId(null);
        assertTrue(CanvasMediaTaskCancelPolicy.canUserCancel(queued, 7L, 7L, false));
        queued.setStatus("RUNNING");
        assertFalse(CanvasMediaTaskCancelPolicy.canUserCancel(queued, 7L, 7L, false));
    }

    private static RightHandMediaTask task(String mediaType, String status) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(1L);
        task.setUserId(7L);
        task.setBizTaskType("canvas_node");
        task.setMediaType(mediaType);
        task.setStatus(status);
        task.setDispatchMode("HEART_ASYNC");
        task.setProviderTaskId("task_h1");
        return task;
    }
}
