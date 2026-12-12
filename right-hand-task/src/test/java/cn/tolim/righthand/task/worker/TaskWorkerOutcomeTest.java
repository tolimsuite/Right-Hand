package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskWorkerOutcomeTest {

    @Test
    void retryDelayIsRequiredExactlyForRetryScheduled() {
        Id taskId = Id.generate();
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId, null))
                        .errorCode());
        assertThrows(BizException.class,
                () -> new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, Duration.ofSeconds(1)));
        assertThrows(BizException.class,
                () -> new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, Duration.ofSeconds(1)));
        assertThrows(BizException.class,
                () -> new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, Duration.ofSeconds(1)));
    }

    @Test
    void carriesAnApprovalPendingOutcomeWithoutADelay() {
        Id taskId = Id.generate();
        TaskWorkerOutcome outcome = new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, null);

        assertEquals(TaskWorkerOutcome.State.APPROVAL_PENDING, outcome.state());
        assertEquals(taskId, outcome.taskId());
        assertNull(outcome.retryDelay());
    }

    @Test
    void comparesByValue() {
        Id taskId = Id.generate();
        TaskWorkerOutcome outcome = new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId,
                Duration.ofSeconds(5));
        assertEquals(outcome, new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId,
                Duration.ofSeconds(5)));
        assertEquals(outcome.hashCode(), new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId,
                Duration.ofSeconds(5)).hashCode());
        assertEquals(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null),
                new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null));
    }
}
