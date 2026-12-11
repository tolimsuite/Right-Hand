package cn.tolim.righthand.request.api;

import java.util.List;

public record TaskPageView(List<TaskView> items, long total, int page, int size, boolean hasNext) {
}
