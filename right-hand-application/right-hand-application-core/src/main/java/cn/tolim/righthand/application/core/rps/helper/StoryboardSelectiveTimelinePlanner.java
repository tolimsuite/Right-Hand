package cn.tolim.righthand.application.core.rps.helper;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class StoryboardSelectiveTimelinePlanner {
    private static final long TAIL_RESERVE = 5001L;

    private StoryboardSelectiveTimelinePlanner() {}

    public static Plan plan(List<ShotPosition> timeline, Set<Long> selectedSceneIds) {
        long maxSortOrder = 0L;
        Long firstSelectedSortOrder = null;
        int selectedSegmentCount = 0;
        boolean previousSelected = false;
        if (timeline != null) {
            for (ShotPosition shot : timeline) {
                if (Objects.isNull(shot)) {
                    continue;
                }
                long sortOrder = Math.max(0L, shot.sortOrder());
                maxSortOrder = Math.max(maxSortOrder, sortOrder);
                boolean selected = selectedSceneIds != null && selectedSceneIds.contains(shot.sceneId());
                if (selected && !previousSelected) {
                    selectedSegmentCount++;
                }
                previousSelected = selected;
                if (selected && (Objects.isNull(firstSelectedSortOrder) || sortOrder < firstSelectedSortOrder)) {
                    firstSelectedSortOrder = sortOrder;
                }
            }
        }
        long insertionBase =
                Objects.isNull(firstSelectedSortOrder) ? maxSortOrder : Math.max(0L, firstSelectedSortOrder - 1L);
        return new Plan(insertionBase, TAIL_RESERVE, selectedSegmentCount);
    }

    public record ShotPosition(Long sceneId, long sortOrder) {}

    public record Plan(long insertionBase, long tailReserve, int selectedSegmentCount) {
        public boolean hasDisjointSelectedSegments() {
            return selectedSegmentCount > 1;
        }

        public long generatedSortOrder(int generatedIndex) {
            return insertionBase + generatedIndex + 1L;
        }

        public long retainedSortOrder(long originalSortOrder) {
            return originalSortOrder > insertionBase ? originalSortOrder + tailReserve : originalSortOrder;
        }
    }
}
