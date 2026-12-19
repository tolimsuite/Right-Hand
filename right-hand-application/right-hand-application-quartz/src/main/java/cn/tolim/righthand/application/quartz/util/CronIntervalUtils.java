package cn.tolim.righthand.application.quartz.util;

import java.util.Date;
import org.quartz.CronExpression;

public final class CronIntervalUtils {
    private static final int SAMPLE_FIRE_TIMES = 5;

    private static final int[] DIVISORS_OF_60 = {1, 2, 3, 4, 5, 6, 10, 12, 15, 20, 30, 60};

    private CronIntervalUtils() {}

    public static long estimateIntervalSeconds(String cron) {
        try {
            CronExpression expression = new CronExpression(cron);
            Date cursor = new Date();
            Date first = expression.getNextValidTimeAfter(cursor);
            if (first == null) {
                return -1;
            }
            Date prev = first;
            long totalGapMs = 0;
            int gapCount = 0;
            for (int i = 0; i < SAMPLE_FIRE_TIMES; i++) {
                Date next = expression.getNextValidTimeAfter(prev);
                if (next == null) {
                    break;
                }
                totalGapMs += next.getTime() - prev.getTime();
                gapCount++;
                prev = next;
            }
            if (gapCount == 0) {
                return -1;
            }
            return Math.round(totalGapMs / (double) gapCount / 1000d);
        } catch (Exception e) {
            return -1;
        }
    }

    public static boolean isWithinRange(String cron, int minSeconds, int maxSeconds) {
        long interval = estimateIntervalSeconds(cron);
        if (interval <= 0) {
            return false;
        }
        if (minSeconds > 0 && interval < minSeconds) {
            return false;
        }
        if (maxSeconds > 0 && interval > maxSeconds) {
            return false;
        }
        return true;
    }

    public static String buildCron(int intervalSeconds) {
        if (intervalSeconds < 60) {
            int step = nearestDivisorOf60(Math.max(1, intervalSeconds));
            if (step >= 60) {
                return "0 * * * * ?";
            }
            return "0/" + step + " * * * * ?";
        }
        int minutes = Math.round(intervalSeconds / 60f);
        if (minutes < 60) {
            if (minutes <= 1) {
                return "0 * * * * ?";
            }
            return "0 0/" + minutes + " * * * ?";
        }
        int hours = Math.min(23, Math.round(minutes / 60f));
        if (hours <= 1) {
            return "0 0 * * * ?";
        }
        return "0 0 0/" + hours + " * * ?";
    }

    private static int nearestDivisorOf60(int seconds) {
        int best = DIVISORS_OF_60[0];
        int bestDiff = Integer.MAX_VALUE;
        for (int divisor : DIVISORS_OF_60) {
            int diff = Math.abs(divisor - seconds);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = divisor;
            }
        }
        return best;
    }
}
