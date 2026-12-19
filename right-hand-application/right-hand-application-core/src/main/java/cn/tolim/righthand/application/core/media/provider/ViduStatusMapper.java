package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import java.util.Locale;
import java.util.Set;

public final class ViduStatusMapper {

    private static final Set<String> PROCESSING_STATES = Set.of("created", "queueing", "processing");
    private static final String SUCCESS_STATE = "success";
    private static final String FAILED_STATE = "failed";

    private ViduStatusMapper() {}

    public static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return ViduConstants.TASK_STATUS_PROCESSING;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        if (SUCCESS_STATE.equals(normalized)) {
            return ViduConstants.TASK_STATUS_SUCCEEDED;
        }
        if (FAILED_STATE.equals(normalized)) {
            return ViduConstants.TASK_STATUS_FAILED;
        }
        return ViduConstants.TASK_STATUS_PROCESSING;
    }

    public static boolean isKnownState(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return PROCESSING_STATES.contains(normalized)
                || SUCCESS_STATE.equals(normalized)
                || FAILED_STATE.equals(normalized);
    }

    public static boolean isProcessingState(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        return PROCESSING_STATES.contains(status.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isTerminalState(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return SUCCESS_STATE.equals(normalized) || FAILED_STATE.equals(normalized);
    }
}
