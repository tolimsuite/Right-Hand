package cn.tolim.righthand.request.dto;

import java.util.List;

public record StoryboardPageView(List<StoryboardView> items, long total, int page, int size, boolean hasNext) {
}
