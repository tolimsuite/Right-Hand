package cn.tolim.righthand.application.core.runtime.assistant;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import java.util.Set;

public final class AssistantRuntimeStepLifecycle {
    private static final Set<String> TERMINAL =
            Set.of("SUCCEEDED", "FAILED", "CANCELLED", "FAILED_PRETASK", "CANCELLED_PRETASK");

    private AssistantRuntimeStepLifecycle() {}

    public static void clearTerminalLease(RightHandRuntimeRunStep step) {
        if (step == null
                || step.getStatus() == null
                || !TERMINAL.contains(step.getStatus())
                || "UNKNOWN".equals(step.getProviderAcceptanceState())) return;
        step.setLeaseOwner(null);
        step.setLeaseUntil(null);
    }
}
