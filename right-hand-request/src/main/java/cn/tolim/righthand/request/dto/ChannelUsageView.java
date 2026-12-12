package cn.tolim.righthand.request.dto;

import java.util.List;

public record ChannelUsageView(int windowHours, String since, List<ChannelUsageItemView> items, long total,
                               int page, int size, boolean hasNext) {
}
