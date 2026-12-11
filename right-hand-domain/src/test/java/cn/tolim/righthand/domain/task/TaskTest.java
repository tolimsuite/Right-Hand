package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskTest {

    private static Task pending() {
        return new Task(Id.generate(), Id.generate(), 1, "draw a cat", Map.of(),
                TaskStatus.PENDING, null, Instant.parse("2026-12-11T00:00:00Z"));
    }

    @Test
    void followsTheFrozenStateMachine() {
        Task running = pending().withStatus(TaskStatus.RUNNING);
        assertEquals(TaskStatus.RUNNING, running.status());
        assertEquals(TaskStatus.RETRYING, running.withStatus(TaskStatus.RETRYING).status());
        assertEquals(TaskStatus.RUNNING,
                running.withStatus(TaskStatus.RETRYING).withStatus(TaskStatus.RUNNING).status());
        Task succeeded = running.withStatus(TaskStatus.SUCCEEDED);
        assertEquals(TaskStatus.SUCCEEDED, succeeded.status());
        assertNull(succeeded.failure());
    }

    @Test
    void failureIsRequiredExactlyForFailedStatus() {
        Task failed = pending().withStatus(TaskStatus.RUNNING)
                .fail(new TaskFailure("AGENT_FAILED", "boom"));
        assertEquals(TaskStatus.FAILED, failed.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "boom"), failed.failure());
        assertEquals(new TaskFailure("AGENT_FAILED", "boom").hashCode(), failed.failure().hashCode());
        assertFalse(failed.failure().toString().isBlank());

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new Task(Id.generate(), Id.generate(), 1, "prompt", Map.of(),
                                TaskStatus.FAILED, null, Instant.now())).errorCode());
        assertThrows(BizException.class,
                () -> new Task(Id.generate(), Id.generate(), 1, "prompt", Map.of(),
                        TaskStatus.RUNNING, new TaskFailure("AGENT_FAILED", "boom"), Instant.now()));
        assertThrows(BizException.class, () -> pending().withStatus(TaskStatus.FAILED));
    }

    @Test
    void rejectsIllegalTransitions() {
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class,
                        () -> pending().withStatus(TaskStatus.SUCCEEDED)).errorCode());
        Task succeeded = pending().withStatus(TaskStatus.RUNNING).withStatus(TaskStatus.SUCCEEDED);
        assertThrows(BizException.class, () -> succeeded.withStatus(TaskStatus.RUNNING));
        assertThrows(BizException.class, () -> succeeded.fail(new TaskFailure("AGENT_FAILED", "boom")));
    }

    @Test
    void validatesCreation() {
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), -1, "prompt",
                Map.of(), TaskStatus.PENDING, null, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), 0, " ",
                Map.of(), TaskStatus.PENDING, null, Instant.now()));
        assertThrows(BizException.class, () -> new TaskFailure("agent_failed", "boom"));
        assertThrows(BizException.class, () -> new TaskFailure("AGENT_FAILED", " "));
    }
}
