package cn.tolim.righthand.request.dto;

public record BillingLedgerView(String taskId, String ledgerId, String state, String amount, String currency) {
}
