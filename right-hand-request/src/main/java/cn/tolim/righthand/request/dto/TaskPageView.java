package cn.tolim.righthand.request.dto;

import java.util.List;

public record TaskPageView(List<TaskView> items, long total, int page, int size, boolean hasNext) {
}
