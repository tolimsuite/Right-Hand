package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApprovalOperationsHashTest {

    @Test
    void hashesTheEmptyBatchCanonically() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                ApprovalOperationsHash.of(List.of()));
    }

    @Test
    void producesLowercaseHexSha256() {
        String hash = ApprovalOperationsHash.of(List.of(operation("element.add", "task-1-op-1", 3)));

        assertEquals(64, hash.length());
        assertTrue(hash.matches("^[0-9a-f]{64}$"));
    }

    @Test
    void ignoresBatchOrder() {
        Operation first = operation("element.add", "task-1-op-1", 3);
        Operation second = operation("element.update", "task-1-op-2", 4);

        assertEquals(ApprovalOperationsHash.of(List.of(first, second)),
                ApprovalOperationsHash.of(List.of(second, first)));
    }

    @Test
    void changesWhenAnyEnvelopeFieldChanges() {
        String baseline = ApprovalOperationsHash.of(List.of(operation("element.add", "task-1-op-1", 3)));

        assertNotEquals(baseline, ApprovalOperationsHash.of(List.of(operation("element.add", "task-1-op-2", 3))));
        assertNotEquals(baseline, ApprovalOperationsHash.of(List.of(operation("element.remove", "task-1-op-1", 3))));
        assertNotEquals(baseline, ApprovalOperationsHash.of(List.of(operation("element.add", "task-1-op-1", 4))));
    }

    @Test
    void changesWhenAnOperationIsAdded() {
        Operation first = operation("element.add", "task-1-op-1", 3);

        assertNotEquals(ApprovalOperationsHash.of(List.of(first)),
                ApprovalOperationsHash.of(List.of(first, operation("element.update", "task-1-op-2", 3))));
    }

    @Test
    void ignoresFieldsOutsideTheCanonicalLine() {
        Operation plain = operation("element.add", "task-1-op-1", 3);
        Operation decorated = new Operation(plain.operationId(), plain.taskId(), plain.type(), plain.target(),
                Map.of("shape", "rect"), new OperationPreconditions("abc", List.of(new FieldPrecondition("x", 1))),
                plain.idempotencyKey(), plain.canvasVersion());

        assertEquals(ApprovalOperationsHash.of(List.of(plain)), ApprovalOperationsHash.of(List.of(decorated)));
    }

    @Test
    void rejectsMissingOperations() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> ApprovalOperationsHash.of(null)).errorCode());
    }

    private static Operation operation(String type, String idempotencyKey, long canvasVersion) {
        return new Operation(Id.generate(), Id.generate(), type, new OperationTarget(Id.generate(), null),
                Map.of("shape", "rect"), null, MutationId.of(idempotencyKey), canvasVersion);
    }
}
