package cn.tolim.righthand.domain.approval;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperationApprovalTest {

    private static final String HASH = "b".repeat(64);
    private static final Instant REQUESTED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2026-12-12T01:00:00Z");

    @Test
    void buildsPendingApproval() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);

        assertEquals(ApprovalStatus.PENDING, approval.status());
        assertEquals(HASH, approval.operationsHash());
        assertNull(approval.decidedAt());
        assertNull(approval.decidedBy());
    }

    @Test
    void buildsDecidedApproval() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH,
                ApprovalStatus.APPROVED, REQUESTED_AT, DECIDED_AT, "reviewer-1");

        assertEquals(ApprovalStatus.APPROVED, approval.status());
        assertEquals(DECIDED_AT, approval.decidedAt());
        assertEquals("reviewer-1", approval.decidedBy());
    }

    @Test
    void exposesTheThreeDecisionStates() {
        assertEquals(3, Arrays.stream(ApprovalStatus.values())
                .filter(status -> status == ApprovalStatus.PENDING
                        || status == ApprovalStatus.APPROVED
                        || status == ApprovalStatus.REJECTED)
                .count());
    }

    @Test
    void rejectsMalformedOperationsHashes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), "B".repeat(64),
                        ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), "abc",
                        ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), null,
                        ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
    }

    @Test
    void rejectsMissingIdentityAndTimestamp() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(null, Id.generate(), HASH,
                        ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), null, HASH,
                        ApprovalStatus.PENDING, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        null, REQUESTED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.PENDING, null, null, null)).errorCode());
    }

    @Test
    void rejectsDecisionFieldsOnAPendingApproval() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.PENDING, REQUESTED_AT, DECIDED_AT, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.PENDING, REQUESTED_AT, null, "reviewer-1")).errorCode());
    }

    @Test
    void rejectsADecidedStatusWithoutDecisionFields() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.REJECTED, REQUESTED_AT, null, "reviewer-1")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.REJECTED, REQUESTED_AT, DECIDED_AT, " ")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new OperationApproval(Id.generate(), Id.generate(), HASH,
                        ApprovalStatus.APPROVED, REQUESTED_AT, DECIDED_AT, null)).errorCode());
    }
}
