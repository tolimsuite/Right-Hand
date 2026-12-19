package cn.tolim.righthand.application.core.rps.helper;

public final class StoryboardDirectWritePolicy {
    private StoryboardDirectWritePolicy() {}

    public static Decision decide(boolean overwrite, boolean hasPersistedTaskShots, boolean selective) {
        boolean firstActualWrite = !hasPersistedTaskShots;
        return new Decision(
                overwrite && firstActualWrite,
                firstActualWrite,
                overwrite && firstActualWrite && !selective,
                firstActualWrite && !selective);
    }

    public static boolean isRefundableBeforeExecution(String status, String billingStatus) {
        boolean notStarted = "PENDING".equalsIgnoreCase(status)
                || "PROCESSING".equalsIgnoreCase(status)
                || "FAILED".equalsIgnoreCase(status);
        return notStarted && "FROZEN".equalsIgnoreCase(billingStatus);
    }

    public static boolean exceedsShotLimit(int persistedCount, int generatedCount, int incomingCount, int maxCount) {
        return (long) persistedCount + generatedCount + incomingCount > maxCount;
    }

    public record Decision(
            boolean replaceStoryboard,
            boolean cleanupNonManualPlots,
            boolean resetSortOrder,
            boolean resetSceneSequence) {}
}
