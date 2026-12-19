package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.util.StrUtil;
import java.util.Objects;

public final class TaskCycleLivenessPolicy {

    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String STATUS_FINALIZING = "FINALIZING";

    private TaskCycleLivenessPolicy() {}

    public static boolean matches(String status, String expectedToken, String persistedToken) {
        if (STATUS_PROCESSING.equals(status) || STATUS_FINALIZING.equals(status)) {
            if (StrUtil.isBlank(expectedToken)) {
                return StrUtil.isBlank(persistedToken);
            }
            return Objects.equals(expectedToken, persistedToken);
        }
        return StrUtil.isNotBlank(expectedToken) && Objects.equals(expectedToken, persistedToken);
    }
}
