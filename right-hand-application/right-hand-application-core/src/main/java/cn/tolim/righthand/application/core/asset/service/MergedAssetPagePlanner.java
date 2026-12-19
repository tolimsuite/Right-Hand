package cn.tolim.righthand.application.core.asset.service;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;

public final class MergedAssetPagePlanner {

    private MergedAssetPagePlanner() {}

    public enum Segment {
        CUSTOM,
        OFFICIAL_RECOMMENDED,
        OFFICIAL_NORMAL
    }

    public static List<Slice> plan(long from, int pageSize, long recommendedCount, long customCount, long normalCount) {
        List<Slice> result = new ArrayList<>();
        long cursor = Math.max(0, from);
        int remaining = Math.max(0, pageSize);
        remaining = append(result, Segment.CUSTOM, cursor, remaining, customCount);
        cursor = Math.max(0, cursor - customCount);
        remaining = append(result, Segment.OFFICIAL_RECOMMENDED, cursor, remaining, recommendedCount);
        cursor = Math.max(0, cursor - recommendedCount);
        append(result, Segment.OFFICIAL_NORMAL, cursor, remaining, normalCount);
        return result;
    }

    private static int append(List<Slice> result, Segment segment, long offset, int remaining, long segmentCount) {
        if (remaining <= 0 || offset >= segmentCount) {
            return remaining;
        }
        int limit = (int) Math.min(remaining, segmentCount - offset);
        result.add(new Slice(segment, offset, limit));
        return remaining - limit;
    }

    @Data
    @AllArgsConstructor
    public static class Slice {
        private Segment segment;
        private long offset;
        private int limit;
    }
}
