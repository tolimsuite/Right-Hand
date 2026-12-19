package cn.tolim.righthand.application.core.runtime.domain;

import java.util.List;

public final class RuntimeRunLifecycle {
    public static final List<String> TERMINAL_STATUSES =
            List.of("SUCCEEDED", "COMPLETED", "FAILED", "STOPPED", "CANCELLED", "CANCELED");

    private RuntimeRunLifecycle() {}

    public static boolean isTerminal(String status) {
        return status != null && TERMINAL_STATUSES.contains(status);
    }
}
