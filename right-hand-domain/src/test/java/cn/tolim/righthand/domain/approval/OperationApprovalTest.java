package cn.tolim.righthand.domain.approval;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperationApprovalTest {

    private static final String HASH = "b".repeat(64);
    private static final Instant REQUESTED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2026-12-12T01:00:00Z");

    @Test
    void buildsPendingApproval() {
        Operation operation = operation();
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                List.of(operation), ApprovalStatus.PENDING, REQUESTED_AT, null, null);

        assertEquals(ApprovalStatus.PENDING, approval.status());
        assertEquals(HASH, approval.operationsHash());
        assertEquals(List.of(operation), approval.operations());
        assertNull(approval.decidedAt());
        assertNull(approval.decidedBy());
    }

    @Test
    void buildsDecidedApproval() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                List.of(), ApprovalStatus.APPROVED, REQUESTED_AT, DECIDED_AT, "reviewer-1");

        assertEquals(ApprovalStatus.APPROVED, approval.status());
        assertEquals(DECIDED_AT, approval.decidedAt());
        assertEquals("reviewer-1", approval.decidedBy());
    }

    @Test
    void copiesOperationsIntoAnImmutableList() {
        Operation operation = operation();
        List<Operation> mutable = new ArrayList<>(List.of(operation));
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                mutable, ApprovalStatus.PENDING, REQUESTED_AT, null, null);
        mutable.clear();

        assertEquals(1, approval.operations().size());
        assertEquals(List.of(operation), approval.operations());
        assertThrows(UnsupportedOperationException.class, () -> approval.operations().add(operation));
    }

    @Test
    void exposesTheFourApprovalStates() {
        assertEquals(4, ApprovalStatus.values().length);
        assertEquals(List.of(ApprovalStatus.PENDING, ApprovalStatus.APPROVED, ApprovalStatus.REJECTED,
                ApprovalStatus.CANCELLED), Arrays.asList(ApprovalStatus.values()));
    }

    @Test
    void buildsACancelledApprovalWithTheSystemDecider() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                List.of(), ApprovalStatus.CANCELLED, REQUESTED_AT, DECIDED_AT, OperationApproval.SYSTEM_DECIDER);

        assertEquals(ApprovalStatus.CANCELLED, approval.status());
        assertEquals(DECIDED_AT, approval.decidedAt());
        assertEquals("system", approval.decidedBy());
    }

    @Test
    void rejectsMalformedOperationsHashes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), "B".repeat(64),
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), "abc",
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), null,
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
    }

    @Test
    void rejectsMissingOperations() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        null, ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
    }

    @Test
    void rejectsMissingIdentityAndTimestamp() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(null, Id.generate(), HASH,
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), null, HASH,
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), null, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.PENDING, null, null, null)).errorCode());
    }

    @Test
    void rejectsDecisionFieldsOnAPendingApproval() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, DECIDED_AT, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.PENDING, REQUESTED_AT, null, "reviewer-1")).errorCode());
    }

    @Test
    void rejectsADecidedStatusWithoutDecisionFields() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.REJECTED, REQUESTED_AT, null, "reviewer-1")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.REJECTED, REQUESTED_AT, DECIDED_AT, " ")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        List.of(), ApprovalStatus.APPROVED, REQUESTED_AT, DECIDED_AT, null)).errorCode());
    }

    private static Operation operation() {
        return new Operation(Id.generate(), Id.generate(), "element.add",
                new OperationTarget(Id.generate(), null), Map.of("shape", "rect"), null,
                MutationId.of("task-1-op-1"), 3);
    }
}
