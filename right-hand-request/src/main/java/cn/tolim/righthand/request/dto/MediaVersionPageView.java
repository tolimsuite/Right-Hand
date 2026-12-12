package cn.tolim.righthand.request.dto;

import java.util.List;

public record MediaVersionPageView(List<MediaVersionView> items, long total, int page, int size,
                                   boolean hasNext) {
}
