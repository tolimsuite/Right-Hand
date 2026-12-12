package cn.tolim.righthand.request.dto;

import java.util.List;

public record ChannelHealthView(int windowHours, String since, List<ChannelHealthItemView> items, long total,
                                int page, int size, boolean hasNext) {
}
