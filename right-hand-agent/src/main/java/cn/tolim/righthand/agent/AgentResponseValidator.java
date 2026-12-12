package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.dto.CheckpointArtifactDto;
import cn.tolim.righthand.agent.dto.ErrorDto;
import cn.tolim.righthand.agent.dto.FieldPreconditionDto;
import cn.tolim.righthand.agent.dto.OperationDto;
import cn.tolim.righthand.agent.dto.OperationPreconditionsDto;
import cn.tolim.righthand.agent.dto.RunRequestDto;
import cn.tolim.righthand.agent.dto.RunResponseDto;
import cn.tolim.righthand.agent.dto.TaskCheckpointDto;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AgentResponseValidator {

    private static final TaskFailure CANCELLED = new TaskFailure("TASK_CANCELLED", "Agent run cancelled");

    public AgentRunResult validate(RunRequestDto request, RunResponseDto response) {
        TaskStatus status = terminalStatus(response.status());
        requireTaskId(request, response);
        List<Operation> operations = operations(request.taskId(), request.canvasId(), response.operations());
        TaskCheckpoint checkpoint = checkpoint(response.checkpoint());
        if (status == TaskStatus.SUCCEEDED) {
            if (response.error() != null) {
                throw invalid("error");
            }
            return AgentRunResult.succeeded(operations, checkpoint, Boolean.TRUE.equals(response.replayed()));
        }
        if (status == TaskStatus.CANCELLED) {
            return AgentRunResult.failed(CANCELLED, checkpoint);
        }
        return AgentRunResult.failed(failure(response.error(), checkpoint, request.taskId()), checkpoint);
    }

    private static void requireTaskId(RunRequestDto request, RunResponseDto response) {
        if (!request.taskId().equals(response.taskId())) {
            throw invalid("taskId");
        }
    }

    private static TaskStatus terminalStatus(TaskStatus status) {
        if (status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED) {
            return status;
        }
        throw invalid("status");
    }

    private static List<Operation> operations(String taskId, String canvasId, List<OperationDto> responseOperations) {
        if (responseOperations == null) {
            throw invalid("operations");
        }
        List<Operation> operations = new ArrayList<>(responseOperations.size());
        Set<String> operationIds = new HashSet<>();
        Set<String> idempotencyKeys = new HashSet<>();
        for (OperationDto dto : responseOperations) {
            if (dto == null) {
                throw invalid("operations");
            }
            if (!taskId.equals(dto.taskId())) {
                throw invalid("operations.taskId");
            }
            Operation operation = operation(dto);
            if (!operationIds.add(operation.operationId().value())) {
                throw invalid("operations.operationId");
            }
            if (!idempotencyKeys.add(operation.idempotencyKey().value())) {
                throw invalid("operations.idempotencyKey");
            }
            if (!operation.target().canvasId().value().equals(canvasId)) {
                throw invalid("operations.target.canvasId");
            }
            operations.add(operation);
        }
        return operations;
    }

    private static Operation operation(OperationDto dto) {
        if (dto.target() == null) {
            throw invalid("operations.target");
        }
        if (dto.canvasVersion() == null) {
            throw invalid("operations.canvasVersion");
        }
        try {
            return new Operation(Id.of(dto.operationId()), Id.of(dto.taskId()), dto.type(),
                    new OperationTarget(Id.of(dto.target().canvasId()),
                            dto.target().elementId() == null ? null : Id.of(dto.target().elementId())),
                    dto.params(), preconditions(dto.preconditions()),
                    MutationId.of(dto.idempotencyKey()), dto.canvasVersion());
        } catch (BizException exception) {
            throw converted(exception, "operation");
        }
    }

    private static OperationPreconditions preconditions(OperationPreconditionsDto dto) {
        if (dto == null) {
            return null;
        }
        List<FieldPrecondition> fields = fields(dto.fields());
        if (fields == null && dto.snapshotHash() == null) {
            throw invalid("operations.preconditions");
        }
        // The contract declares minItems 1: an empty fields array is invalid even next to a snapshot hash.
        if (fields != null && fields.isEmpty()) {
            throw invalid("operations.preconditions.fields");
        }
        return new OperationPreconditions(dto.snapshotHash(), fields);
    }

    private static List<FieldPrecondition> fields(List<FieldPreconditionDto> fields) {
        if (fields == null) {
            return null;
        }
        List<FieldPrecondition> mapped = new ArrayList<>(fields.size());
        for (FieldPreconditionDto field : fields) {
            if (field == null) {
                throw invalid("operations.preconditions.fields");
            }
            mapped.add(new FieldPrecondition(field.path(), field.expected()));
        }
        return mapped;
    }

    private static TaskCheckpoint checkpoint(TaskCheckpointDto dto) {
        if (dto == null) {
            return null;
        }
        try {
            return new TaskCheckpoint(dto.providerTaskIds(), artifacts(dto.artifacts()), dto.resumeToken(),
                    updatedAt(dto.updatedAt()));
        } catch (BizException exception) {
            throw converted(exception, "checkpoint");
        }
    }

    private static List<CheckpointArtifact> artifacts(List<CheckpointArtifactDto> artifacts) {
        if (artifacts == null) {
            throw invalid("checkpoint.artifacts");
        }
        List<CheckpointArtifact> mapped = new ArrayList<>(artifacts.size());
        for (CheckpointArtifactDto artifact : artifacts) {
            if (artifact == null) {
                throw invalid("checkpoint.artifacts");
            }
            mapped.add(new CheckpointArtifact(artifact.uri(), artifact.sha256(), artifact.sizeBytes()));
        }
        return mapped;
    }

    private static Instant updatedAt(String updatedAt) {
        if (updatedAt == null) {
            throw invalid("checkpoint.updatedAt");
        }
        try {
            return Instant.parse(updatedAt);
        } catch (DateTimeParseException exception) {
            throw invalid(exception, "checkpoint.updatedAt");
        }
    }

    private static TaskFailure failure(ErrorDto error, TaskCheckpoint checkpoint, String taskId) {
        if (error == null) {
            throw invalid("error");
        }
        if (ToolApprovalCodes.APPROVAL_REQUIRED.equals(error.code())
                && (checkpoint == null || checkpoint.resumeToken() == null || checkpoint.resumeToken().isBlank())) {
            // An approval-blocked run stays actionable only when the reply carries the checkpoint that resumes it.
            throw new BizException(AgentErrorCode.AGENT_TOOL_APPROVAL_REQUIRED, taskId);
        }
        try {
            return new TaskFailure(error.code(), error.message());
        } catch (BizException exception) {
            throw invalid(exception, "error");
        }
    }

    private static BizException converted(BizException exception, String detail) {
        if (exception.errorCode() == AgentErrorCode.INVALID_RESPONSE) {
            return exception;
        }
        return invalid(exception, detail);
    }

    private static BizException invalid(String detail) {
        return new BizException(AgentErrorCode.INVALID_RESPONSE, detail);
    }

    private static BizException invalid(Throwable cause, String detail) {
        return new BizException(AgentErrorCode.INVALID_RESPONSE, cause, detail);
    }
}
