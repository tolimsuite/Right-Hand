package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.util.StrUtil;
import java.math.BigDecimal;
import java.util.Objects;

public final class StoryboardResumeBillingExecutor {
    private static final String RESUME_MARKER_PREFIX = "RESUME_TRACE:";

    private StoryboardResumeBillingExecutor() {}

    public static BillingResult execute(Runnable settleAction, Runnable refundAction) {
        Objects.requireNonNull(settleAction, "settleAction");
        Objects.requireNonNull(refundAction, "refundAction");
        try {
            settleAction.run();
            refundAction.run();
            return new BillingResult(true, null);
        } catch (RuntimeException e) {
            return new BillingResult(false, e);
        }
    }

    public static boolean isPrimaryBillingPending(String billingStatus) {
        return "FROZEN".equalsIgnoreCase(billingStatus)
                || "SETTLING".equalsIgnoreCase(billingStatus)
                || "REFUNDING".equalsIgnoreCase(billingStatus)
                || "PARTIAL_SUCCESS".equalsIgnoreCase(billingStatus);
    }

    public static boolean isResumeExecution(String taskRemark, boolean hasSucceededBatch) {
        return hasSucceededBatch || StrUtil.startWith(taskRemark, RESUME_MARKER_PREFIX);
    }

    public static ResumeMarker parseMarker(String marker) {
        String frozenSeparatorValue = "|FROZEN:";
        if (!StrUtil.startWith(marker, RESUME_MARKER_PREFIX)) {
            throw new IllegalArgumentException("invalid resume marker");
        }
        int frozenSeparator = marker.indexOf(frozenSeparatorValue);
        if (frozenSeparator <= RESUME_MARKER_PREFIX.length()) {
            throw new IllegalArgumentException("invalid resume marker");
        }
        String traceId = marker.substring(RESUME_MARKER_PREFIX.length(), frozenSeparator);
        BigDecimal frozenAmount = new BigDecimal(marker.substring(frozenSeparator + frozenSeparatorValue.length()));
        int roundSeparator = traceId.lastIndexOf("_r");
        if (roundSeparator <= 0 || roundSeparator + 2 >= traceId.length()) {
            throw new IllegalArgumentException("invalid resume marker");
        }
        int retryRound = Integer.parseInt(traceId.substring(roundSeparator + 2));
        if (StrUtil.isBlank(traceId) || frozenAmount.signum() < 0 || retryRound < 1) {
            throw new IllegalArgumentException("invalid resume marker");
        }
        return new ResumeMarker(traceId, frozenAmount, retryRound);
    }

    public static String terminalBatchBillingStatus(boolean wholeTaskRefunded, boolean batchSucceeded) {
        if (wholeTaskRefunded || !batchSucceeded) {
            return "REFUNDED";
        }
        return "SETTLED";
    }

    public record BillingResult(boolean succeeded, RuntimeException error) {}

    public record ResumeMarker(String traceId, BigDecimal frozenAmount, int retryRound) {}
}
