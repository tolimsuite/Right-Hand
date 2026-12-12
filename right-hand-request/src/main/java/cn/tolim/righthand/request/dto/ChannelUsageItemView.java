package cn.tolim.righthand.request.dto;

public record ChannelUsageItemView(String channelName, String capability, long invocations, long successes,
                                   long failures, long averageLatencyMs) {
}
