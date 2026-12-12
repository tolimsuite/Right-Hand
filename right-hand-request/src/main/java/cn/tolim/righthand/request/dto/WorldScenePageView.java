package cn.tolim.righthand.request.dto;

import java.util.List;

public record WorldScenePageView(List<WorldSceneView> items, long total, int page, int size, boolean hasNext) {
}
