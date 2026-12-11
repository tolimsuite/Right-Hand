package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA = "a".repeat(64);

    private static Task pending() {
        return new Task(Id.generate(), Id.generate(), 1, "draw a cat", null, null, Map.of(),
                TaskStatus.PENDING, null, null, 0, CREATED_AT);
    }

    private static Task running() {
        return new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", Map.of(),
                TaskStatus.RUNNING, null, null, 1, CREATED_AT);
    }

    private static TaskCheckpoint checkpoint() {
        return new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)), "resume-1", CREATED_AT);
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
                        () -> new Task(Id.generate(), Id.generate(), 1, "prompt", null, null, Map.of(),
                                TaskStatus.FAILED, null, null, 0, Instant.now())).errorCode());
        assertThrows(BizException.class,
                () -> new Task(Id.generate(), Id.generate(), 1, "prompt", null, null, Map.of(),
                        TaskStatus.RUNNING, new TaskFailure("AGENT_FAILED", "boom"), null, 0, Instant.now()));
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
    void cancelsFromEveryNonTerminalState() {
        Task cancelledPending = pending().withStatus(TaskStatus.CANCELLED);
        assertEquals(TaskStatus.CANCELLED, cancelledPending.status());
        assertNull(cancelledPending.failure());

        Task running = running().withAttempt();
        Task cancelledRunning = running.withStatus(TaskStatus.CANCELLED);
        assertEquals(TaskStatus.CANCELLED, cancelledRunning.status());
        assertNull(cancelledRunning.failure());
        assertEquals(2, cancelledRunning.attemptCount());
        assertEquals(running.checkpoint(), cancelledRunning.checkpoint());
        assertEquals(cancelledRunning, running.withStatus(TaskStatus.CANCELLED));

        Task retrying = running.withStatus(TaskStatus.RETRYING);
        assertEquals(TaskStatus.CANCELLED, retrying.withStatus(TaskStatus.CANCELLED).status());
    }

    @Test
    void terminalStatesCannotBeCancelled() {
        Task cancelled = pending().withStatus(TaskStatus.CANCELLED);
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> cancelled.withStatus(TaskStatus.CANCELLED)).errorCode());
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> cancelled.withStatus(TaskStatus.RUNNING)).errorCode());
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> cancelled.withStatus(TaskStatus.SUCCEEDED)).errorCode());
        assertThrows(BizException.class, () -> cancelled.fail(new TaskFailure("AGENT_FAILED", "boom")));

        Task succeeded = pending().withStatus(TaskStatus.RUNNING).withStatus(TaskStatus.SUCCEEDED);
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> succeeded.withStatus(TaskStatus.CANCELLED)).errorCode());
        Task failed = pending().withStatus(TaskStatus.RUNNING).fail(new TaskFailure("AGENT_FAILED", "boom"));
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> failed.withStatus(TaskStatus.CANCELLED)).errorCode());
    }

    @Test
    void incrementsAttemptsWithoutChangingStatus() {
        Task running = pending().withStatus(TaskStatus.RUNNING);
        Task first = running.withAttempt();
        assertEquals(1, first.attemptCount());
        assertEquals(TaskStatus.RUNNING, first.status());
        assertEquals(2, first.withAttempt().attemptCount());
        assertEquals(running.taskId(), first.taskId());
        assertEquals(running.canvasId(), first.canvasId());
        assertEquals(running.options(), first.options());
        assertEquals(running.checkpoint(), first.checkpoint());
        assertEquals(running.createdAt(), first.createdAt());
        assertEquals(TaskStatus.RETRYING, running.withStatus(TaskStatus.RETRYING).withAttempt().status());
        assertEquals(TaskStatus.PENDING, pending().withAttempt().status());
    }

    @Test
    void rejectsAttemptOverflow() {
        Task exhausted = new Task(Id.generate(), Id.generate(), 1, "prompt", null, null, Map.of(),
                TaskStatus.RUNNING, null, null, Integer.MAX_VALUE, CREATED_AT);
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, exhausted::withAttempt).errorCode());
    }

    @Test
    void replacesCheckpointWithoutChangingStatusOrAttempts() {
        Task running = pending().withStatus(TaskStatus.RUNNING).withAttempt();
        Task checkpointed = running.withCheckpoint(checkpoint());
        assertEquals(checkpoint(), checkpointed.checkpoint());
        assertEquals(TaskStatus.RUNNING, checkpointed.status());
        assertEquals(1, checkpointed.attemptCount());
        assertNull(checkpointed.withCheckpoint(null).checkpoint());
    }

    @Test
    void transitionsPreserveAttemptsAndCheckpoints() {
        TaskCheckpoint checkpoint = checkpoint();
        Task running = new Task(Id.generate(), Id.generate(), 1, "prompt", null, null, Map.of(),
                TaskStatus.RUNNING, null, checkpoint, 2, CREATED_AT);
        Task retrying = running.withStatus(TaskStatus.RETRYING);
        assertEquals(2, retrying.attemptCount());
        assertEquals(checkpoint, retrying.checkpoint());
        Task failed = running.fail(new TaskFailure("AGENT_FAILED", "boom"));
        assertEquals(2, failed.attemptCount());
        assertEquals(checkpoint, failed.checkpoint());
        Task succeeded = running.withStatus(TaskStatus.SUCCEEDED);
        assertEquals(2, succeeded.attemptCount());
        assertEquals(checkpoint, succeeded.checkpoint());
    }

    @Test
    void transitionsPreserveProviderAndModel() {
        Task running = running();
        assertEquals("openai", running.providerId());
        assertEquals("gpt-image-1", running.modelId());
        for (Task next : List.of(running.withAttempt(), running.withCheckpoint(checkpoint()),
                running.withStatus(TaskStatus.RETRYING), running.withStatus(TaskStatus.SUCCEEDED),
                running.withStatus(TaskStatus.CANCELLED),
                running.fail(new TaskFailure("AGENT_FAILED", "boom")))) {
            assertEquals("openai", next.providerId());
            assertEquals("gpt-image-1", next.modelId());
        }
    }

    @Test
    void acceptsAbsentProviderAndModelButRejectsBlankOnes() {
        assertNull(pending().providerId());
        assertNull(pending().modelId());

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new Task(Id.generate(), Id.generate(), 0, "prompt", " ", null, Map.of(),
                                TaskStatus.PENDING, null, null, 0, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new Task(Id.generate(), Id.generate(), 0, "prompt", null, "", Map.of(),
                                TaskStatus.PENDING, null, null, 0, CREATED_AT)).errorCode());
    }

    @Test
    void comparesByValue() {
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        Task task = new Task(taskId, canvasId, 1, "prompt", "openai", "gpt-image-1", Map.of("key", "value"),
                TaskStatus.PENDING, null, null, 0, CREATED_AT);
        Task same = new Task(taskId, canvasId, 1, "prompt", "openai", "gpt-image-1", Map.of("key", "value"),
                TaskStatus.PENDING, null, null, 0, CREATED_AT);
        assertEquals(task, same);
        assertEquals(task.hashCode(), same.hashCode());
        assertNotEquals(task, same.withAttempt());
        assertNotEquals(task, same.withCheckpoint(checkpoint()));
        assertTrue(task.toString().contains(taskId.value()));
        assertTrue(task.toString().contains("attemptCount=0"));
    }

    @Test
    void validatesCreation() {
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), -1, "prompt",
                null, null, Map.of(), TaskStatus.PENDING, null, null, 0, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), 0, " ",
                null, null, Map.of(), TaskStatus.PENDING, null, null, 0, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), 0, "prompt",
                null, null, Map.of(), TaskStatus.PENDING, null, null, -1, Instant.now()));
        assertThrows(BizException.class, () -> new Task(null, Id.generate(), 0, "prompt",
                null, null, Map.of(), TaskStatus.PENDING, null, null, 0, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), null, 0, "prompt",
                null, null, Map.of(), TaskStatus.PENDING, null, null, 0, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), 0, "prompt",
                null, null, Map.of(), null, null, null, 0, Instant.now()));
        assertThrows(BizException.class, () -> new Task(Id.generate(), Id.generate(), 0, "prompt",
                null, null, Map.of(), TaskStatus.PENDING, null, null, 0, null));
        assertThrows(BizException.class, () -> new TaskFailure("agent_failed", "boom"));
        assertThrows(BizException.class, () -> new TaskFailure("AGENT_FAILED", " "));
    }
}
