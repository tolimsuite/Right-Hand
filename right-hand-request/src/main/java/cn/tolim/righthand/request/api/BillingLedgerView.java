package cn.tolim.righthand.request.api;

public record BillingLedgerView(String taskId, String ledgerId, String state, String amount, String currency) {
}
