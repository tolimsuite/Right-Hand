package cn.tolim.righthand.application.core.media.util;

public final class TaskLivenessDecider {
    private TaskLivenessDecider() {}

    public enum Verdict {
        ALIVE,
        STALLED,
        EXPIRED
    }

    public static Verdict decide(
            long nowMs, long acceptedAtMs, long lastProgressAtMs, int maxLifeSeconds, int progressTimeoutSeconds) {
        long progressAt = Math.max(lastProgressAtMs, acceptedAtMs);
        if (nowMs - progressAt > (long) progressTimeoutSeconds * 1000L) {
            return nowMs - acceptedAtMs > (long) maxLifeSeconds * 1000L ? Verdict.EXPIRED : Verdict.STALLED;
        }
        return Verdict.ALIVE;
    }
}
