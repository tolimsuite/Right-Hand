package cn.tolim.righthand.application.core.media.model;

import lombok.Data;

@Data
public class ScheduleStrategy {

    private static final int FALLBACK_MAX_LIFE_SECONDS = 3600;

    private String dispatchMode;

    private Boolean supportsCallback;

    private int firstPollDelaySeconds;

    private int baseIntervalSeconds;

    private int maxIntervalSeconds;

    private double backoffFactor;

    private int maxRetryCount;

    private int maxConsecutiveQueryFailures = 3;

    private int maxLifeSeconds;

    private int progressTimeoutSeconds;

    private Double lifeSecondsPerVideoSecond;

    public int effectiveMaxLifeSeconds() {
        return maxLifeSeconds > 0 ? maxLifeSeconds : FALLBACK_MAX_LIFE_SECONDS;
    }

    public int effectiveProgressTimeoutSeconds() {
        return progressTimeoutSeconds > 0 ? progressTimeoutSeconds : effectiveMaxLifeSeconds();
    }

    public static ScheduleStrategy defaultImage() {
        ScheduleStrategy s = new ScheduleStrategy();
        s.setDispatchMode("POLL_ONLY");
        s.setFirstPollDelaySeconds(5);
        s.setBaseIntervalSeconds(5);
        s.setMaxIntervalSeconds(30);
        s.setBackoffFactor(1.5);
        s.setMaxRetryCount(120);
        s.setMaxLifeSeconds(1800);
        s.setProgressTimeoutSeconds(300);
        return s;
    }

    public static ScheduleStrategy defaultVideo() {
        ScheduleStrategy s = new ScheduleStrategy();
        s.setDispatchMode("POLL_ONLY");
        s.setFirstPollDelaySeconds(30);
        s.setBaseIntervalSeconds(30);
        s.setMaxIntervalSeconds(120);
        s.setBackoffFactor(1.5);
        s.setMaxRetryCount(60);
        s.setMaxLifeSeconds(3600);
        s.setProgressTimeoutSeconds(600);
        s.setLifeSecondsPerVideoSecond(120d);
        return s;
    }

    public static ScheduleStrategy defaultAudio() {
        ScheduleStrategy s = new ScheduleStrategy();
        s.setDispatchMode("POLL_ONLY");
        s.setFirstPollDelaySeconds(5);
        s.setBaseIntervalSeconds(5);
        s.setMaxIntervalSeconds(30);
        s.setBackoffFactor(1.5);
        s.setMaxRetryCount(60);
        s.setMaxLifeSeconds(1800);
        s.setProgressTimeoutSeconds(300);
        return s;
    }
}
