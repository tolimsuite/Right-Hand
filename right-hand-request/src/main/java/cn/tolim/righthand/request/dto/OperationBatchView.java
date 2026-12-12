package cn.tolim.righthand.request.dto;

import java.util.List;
import java.util.Map;

public record OperationBatchView(boolean replayed, List<ReceiptView> receipts) {

    public record ReceiptView(String operationId, String idempotencyKey, String digest,
                              Map<String, Object> result, long baseRevision, String appliedAt) {
    }
}
