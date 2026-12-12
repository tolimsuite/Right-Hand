package cn.tolim.righthand.request.dto;

import java.util.List;

public record TemplatePageView(List<TemplateView> items, long total, int page, int size, boolean hasNext) {
}
