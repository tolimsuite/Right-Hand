package cn.tolim.righthand.request.dto;

import java.util.List;

public record TimelinePageView(List<TimelineTrackView> items, long total, int page, int size, boolean hasNext) {
}
