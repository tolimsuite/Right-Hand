package cn.tolim.righthand.application.core.runtime.assistant;

import java.util.Objects;

public final class NativeDecisionValidationRejectedException extends RuntimeException {
    private final AssistantDecisionValidationFeedback feedback;
    private final NativeRejectedSourceIdentity sourceIdentity;

    public NativeDecisionValidationRejectedException(
            AssistantDecisionValidationFeedback feedback, NativeRejectedSourceIdentity sourceIdentity) {
        super("NATIVE_DECISION_VALIDATION_REJECTED");
        this.feedback = Objects.requireNonNull(feedback, "feedback");
        this.sourceIdentity = Objects.requireNonNull(sourceIdentity, "sourceIdentity");
    }

    public AssistantDecisionValidationFeedback feedback() {
        return feedback;
    }

    public NativeRejectedSourceIdentity sourceIdentity() {
        return sourceIdentity;
    }
}
