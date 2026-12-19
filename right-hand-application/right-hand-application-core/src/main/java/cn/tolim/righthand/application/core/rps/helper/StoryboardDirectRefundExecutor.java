package cn.tolim.righthand.application.core.rps.helper;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class StoryboardDirectRefundExecutor {
    private StoryboardDirectRefundExecutor() {}

    public static RefundResult execute(BooleanSupplier refundAction) {
        Objects.requireNonNull(refundAction, "refundAction");
        try {
            return new RefundResult(refundAction.getAsBoolean(), null);
        } catch (RuntimeException e) {
            return new RefundResult(false, e);
        }
    }

    public record RefundResult(boolean succeeded, RuntimeException error) {}
}
