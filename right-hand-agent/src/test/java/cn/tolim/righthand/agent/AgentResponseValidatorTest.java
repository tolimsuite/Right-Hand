package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.dto.CheckpointArtifactDto;
import cn.tolim.righthand.agent.dto.ErrorDto;
import cn.tolim.righthand.agent.dto.FieldPreconditionDto;
import cn.tolim.righthand.agent.dto.OperationDto;
import cn.tolim.righthand.agent.dto.OperationPreconditionsDto;
import cn.tolim.righthand.agent.dto.OperationTargetDto;
import cn.tolim.righthand.agent.dto.RunRequestDto;
import cn.tolim.righthand.agent.dto.RunResponseDto;
import cn.tolim.righthand.agent.dto.TaskCheckpointDto;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentResponseValidatorTest {

    private static final String TASK_ID = "11111111-1111-4111-8111-111111111111";
    private static final String OTHER_TASK_ID = "77777777-7777-4777-8777-777777777777";
    private static final String CANVAS_ID = "22222222-2222-4222-8222-222222222222";
    private static final String OTHER_CANVAS_ID = "66666666-6666-4666-8666-666666666666";
    private static final String OPERATION_ID = "33333333-3333-4333-8333-333333333333";
    private static final String OTHER_OPERATION_ID = "55555555-5555-4555-8555-555555555555";
    private static final String ELEMENT_ID = "44444444-4444-4444-8444-444444444444";
    private static final String SHA = "a".repeat(64);
    private static final Instant UPDATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final AgentResponseValidator validator = new AgentResponseValidator();

    @Test
    void mapsSuccessfulResponseWithOperationsCheckpointAndReplay() {
        TaskCheckpointDto checkpoint = new TaskCheckpointDto(List.of("provider-1"),
                List.of(new CheckpointArtifactDto("file:///artifact.md", SHA, 12L)),
                "resume-1", UPDATED_AT.toString());
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.SUCCEEDED,
                List.of(operation(OPERATION_ID, "task-1-op-1")), null, true, checkpoint);

        AgentRunResult result = validator.validate(request(), response);

        assertTrue(result.succeeded());
        assertTrue(result.replayed());
        assertNull(result.failure());
        assertEquals(1, result.operations().size());
        Operation operation = result.operations().getFirst();
        assertEquals(OPERATION_ID, operation.operationId().value());
        assertEquals(TASK_ID, operation.taskId().value());
        assertEquals(ELEMENT_ID, operation.target().elementId().value());
        assertEquals("old", operation.preconditions().fields().getFirst().expected());
        assertEquals(3, operation.canvasVersion());
        TaskCheckpoint resultCheckpoint = result.checkpoint();
        assertEquals(List.of("provider-1"), resultCheckpoint.providerTaskIds());
        assertEquals("resume-1", resultCheckpoint.resumeToken());
        assertEquals(UPDATED_AT, resultCheckpoint.updatedAt());
        CheckpointArtifact artifact = resultCheckpoint.artifacts().getFirst();
        assertEquals("file:///artifact.md", artifact.uri());
        assertEquals(SHA, artifact.sha256());
        assertEquals(12L, artifact.sizeBytes());
    }

    @Test
    void rejectsAResponseForAnotherTask() {
        RunResponseDto response = new RunResponseDto(OTHER_TASK_ID, TaskStatus.SUCCEEDED, List.of(),
                null, false, null);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("taskId"), exception.arguments());
    }

    @Test
    void rejectsAnOperationOwnedByAnotherTask() {
        OperationDto operation = new OperationDto(OPERATION_ID, OTHER_TASK_ID, "element.add",
                new OperationTargetDto(CANVAS_ID, ELEMENT_ID), Map.of(), null, "task-1-op-1", 3L);

        BizException exception = assertInvalid(() -> validator.validate(request(), succeeded(List.of(operation))));

        assertEquals(List.of("operations.taskId"), exception.arguments());
    }

    @Test
    void mapsAnApprovalBlockedFailureWithItsResumeCheckpoint() {
        TaskCheckpointDto checkpoint = new TaskCheckpointDto(List.of(), List.of(), "resume-approval",
                UPDATED_AT.toString());
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.FAILED, List.of(),
                new ErrorDto(ToolApprovalCodes.APPROVAL_REQUIRED, "tool_approval_required: probe token-1", null),
                false, checkpoint);

        AgentRunResult result = validator.validate(request(), response);

        assertFalse(result.succeeded());
        assertEquals(new TaskFailure("AGENT_TOOL_APPROVAL_REQUIRED",
                "tool_approval_required: probe token-1"), result.failure());
        assertEquals("resume-approval", result.checkpoint().resumeToken());
    }

    @Test
    void rejectsAnApprovalBlockedFailureWithoutAResumeCheckpoint() {
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.FAILED, List.of(),
                new ErrorDto(ToolApprovalCodes.APPROVAL_REQUIRED, "tool_approval_required: probe token-1", null),
                false, null);

        BizException exception = assertThrows(BizException.class, () -> validator.validate(request(), response));

        assertEquals(AgentErrorCode.AGENT_TOOL_APPROVAL_REQUIRED, exception.errorCode());
        assertEquals(List.of(TASK_ID), exception.arguments());
    }

    @Test
    void rejectsDuplicateOperationIds() {
        RunResponseDto response = succeeded(List.of(
                operation(OPERATION_ID, "task-1-op-1"),
                operation(OPERATION_ID, "task-1-op-2")));

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("operations.operationId"), exception.arguments());
    }

    @Test
    void rejectsDuplicateIdempotencyKeys() {
        RunResponseDto response = succeeded(List.of(
                operation(OPERATION_ID, "task-1-op-1"),
                operation(OTHER_OPERATION_ID, "task-1-op-1")));

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("operations.idempotencyKey"), exception.arguments());
    }

    @Test
    void rejectsOperationTargetingAnotherCanvas() {
        RunResponseDto response = succeeded(List.of(
                operation(OPERATION_ID, "task-1-op-1", OTHER_CANVAS_ID)));

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("operations.target.canvasId"), exception.arguments());
    }

    @Test
    void rejectsSucceededStatusCarryingAnError() {
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.SUCCEEDED, List.of(),
                new ErrorDto("AGENT_FAILED", "boom", null), false, null);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("error"), exception.arguments());
    }

    @Test
    void rejectsFailedStatusWithoutAnError() {
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.FAILED, List.of(),
                null, false, null);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("error"), exception.arguments());
    }

    @Test
    void rejectsNonTerminalStatus() {
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.RUNNING, List.of(),
                null, false, null);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("status"), exception.arguments());
    }

    @Test
    void mapsCancelledTerminalStateToCancelledFailure() {
        TaskCheckpointDto checkpoint = new TaskCheckpointDto(List.of("provider-1"), List.of(), null,
                UPDATED_AT.toString());
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.CANCELLED, List.of(),
                null, false, checkpoint);

        AgentRunResult result = validator.validate(request(), response);

        assertFalse(result.succeeded());
        assertEquals(new TaskFailure("TASK_CANCELLED", "Agent run cancelled"), result.failure());
        assertEquals(List.of(), result.operations());
        assertFalse(result.replayed());
        assertEquals(List.of("provider-1"), result.checkpoint().providerTaskIds());
    }

    @Test
    void rejectsEmptyPreconditionFieldsEvenWithSnapshotHash() {
        OperationDto operation = new OperationDto(OPERATION_ID, TASK_ID, "element.add",
                new OperationTargetDto(CANVAS_ID, ELEMENT_ID), Map.of(),
                new OperationPreconditionsDto(SHA, List.of()), "task-1-op-1", 3L);

        BizException exception = assertInvalid(() -> validator.validate(request(), succeeded(List.of(operation))));

        assertEquals(List.of("operations.preconditions.fields"), exception.arguments());
    }

    @Test
    void rejectsPreconditionsWithoutSnapshotHashOrFields() {
        OperationDto operation = new OperationDto(OPERATION_ID, TASK_ID, "element.add",
                new OperationTargetDto(CANVAS_ID, ELEMENT_ID), Map.of(),
                new OperationPreconditionsDto(null, null), "task-1-op-1", 3L);

        BizException exception = assertInvalid(() -> validator.validate(request(), succeeded(List.of(operation))));

        assertEquals(List.of("operations.preconditions"), exception.arguments());
    }

    @Test
    void mapsFailedResponseToFailureResult() {
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.FAILED, List.of(),
                new ErrorDto("AGENT_FAILED", "model timeout", "trace-1"), false, null);

        AgentRunResult result = validator.validate(request(), response);

        assertFalse(result.succeeded());
        assertEquals(new TaskFailure("AGENT_FAILED", "model timeout"), result.failure());
        assertEquals(List.of(), result.operations());
        assertFalse(result.replayed());
        assertNull(result.checkpoint());
    }

    @Test
    void rejectsCheckpointArtifactWithMalformedSha256() {
        TaskCheckpointDto checkpoint = new TaskCheckpointDto(List.of(),
                List.of(new CheckpointArtifactDto("file:///artifact.md", "short", null)),
                null, UPDATED_AT.toString());
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.SUCCEEDED, List.of(),
                null, false, checkpoint);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("checkpoint"), exception.arguments());
    }

    @Test
    void rejectsCheckpointWithMalformedUpdatedAt() {
        TaskCheckpointDto checkpoint = new TaskCheckpointDto(List.of(), List.of(), null, "yesterday");
        RunResponseDto response = new RunResponseDto(TASK_ID, TaskStatus.SUCCEEDED, List.of(),
                null, false, checkpoint);

        BizException exception = assertInvalid(() -> validator.validate(request(), response));

        assertEquals(List.of("checkpoint.updatedAt"), exception.arguments());
    }

    @Test
    void rejectsOperationTypeOutsideTheDomainActionPattern() {
        OperationDto operation = new OperationDto(OPERATION_ID, TASK_ID, "Element.Add",
                new OperationTargetDto(CANVAS_ID, null), Map.of(), null, "task-1-op-1", 3L);

        BizException exception = assertInvalid(() -> validator.validate(request(), succeeded(List.of(operation))));

        assertEquals(List.of("operation"), exception.arguments());
    }

    private static RunRequestDto request() {
        return new RunRequestDto(TASK_ID, CANVAS_ID, 3L, "draw a diagram", Map.of("model", "fast"), null);
    }

    private static OperationDto operation(String operationId, String idempotencyKey) {
        return operation(operationId, idempotencyKey, CANVAS_ID);
    }

    private static OperationDto operation(String operationId, String idempotencyKey, String canvasId) {
        return new OperationDto(operationId, TASK_ID, "element.add",
                new OperationTargetDto(canvasId, ELEMENT_ID), Map.of("text", "hello"),
                new OperationPreconditionsDto(null, List.of(new FieldPreconditionDto("content.text", "old"))),
                idempotencyKey, 3L);
    }

    private static RunResponseDto succeeded(List<OperationDto> operations) {
        return new RunResponseDto(TASK_ID, TaskStatus.SUCCEEDED, operations, null, true, null);
    }

    private static BizException assertInvalid(Executable executable) {
        BizException exception = assertThrows(BizException.class, executable);
        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        return exception;
    }
}
