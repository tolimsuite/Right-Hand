package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationReceiptTest {

    private static final String DIGEST = "a".repeat(64);
    private static final Instant APPLIED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void keepsTheReceiptFields() {
        Id canvasId = Id.generate();
        Id operationId = Id.generate();
        MutationId key = MutationId.of("mutation-0001");

        OperationReceipt receipt = new OperationReceipt(canvasId, key, operationId, DIGEST,
                Map.of("canvasVersion", 8), 7, APPLIED_AT);

        assertEquals(canvasId, receipt.canvasId());
        assertEquals(key, receipt.idempotencyKey());
        assertEquals(operationId, receipt.operationId());
        assertEquals(DIGEST, receipt.digest());
        assertEquals(Map.of("canvasVersion", 8), receipt.result());
        assertEquals(7, receipt.baseRevision());
        assertEquals(APPLIED_AT, receipt.appliedAt());
    }

    @Test
    void rejectsMalformedDigest() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> receipt("ABC", Map.of(), 0)).errorCode());
    }

    @Test
    void rejectsMissingDigest() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> receipt(null, Map.of(), 0)).errorCode());
    }

    @Test
    void rejectsNegativeBaseRevision() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> receipt(DIGEST, Map.of(), -1)).errorCode());
    }

    @Test
    void rejectsMissingResult() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> receipt(DIGEST, null, 0)).errorCode());
    }

    @Test
    void applyResultReportsReplayAndReceipts() {
        OperationReceipt receipt = receipt(DIGEST, Map.of(), 0);

        ApplyResult replay = new ApplyResult(true, List.of(receipt));
        ApplyResult applied = new ApplyResult(false, List.of());

        assertTrue(replay.replayed());
        assertEquals(List.of(receipt), replay.receipts());
        assertFalse(applied.replayed());
        assertEquals(List.of(), applied.receipts());
    }

    @Test
    void applyResultRejectsMissingReceipts() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ApplyResult(false, null)).errorCode());
    }

    private static OperationReceipt receipt(String digest, Map<String, Object> result, long baseRevision) {
        return new OperationReceipt(Id.generate(), MutationId.of("mutation-0001"), Id.generate(),
                digest, result, baseRevision, APPLIED_AT);
    }
}
