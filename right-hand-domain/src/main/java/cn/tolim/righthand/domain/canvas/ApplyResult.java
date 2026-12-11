package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record ApplyResult(boolean replayed, List<OperationReceipt> receipts) {

    public ApplyResult {
        receipts = List.copyOf(Validate.notNull(receipts, "receipts"));
    }
}
