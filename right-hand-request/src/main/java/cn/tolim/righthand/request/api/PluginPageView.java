package cn.tolim.righthand.request.api;

import java.util.List;

public record PluginPageView(List<PluginView> items, long total, int page, int size, boolean hasNext) {
}
