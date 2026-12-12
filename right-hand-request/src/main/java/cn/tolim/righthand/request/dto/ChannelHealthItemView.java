package cn.tolim.righthand.request.dto;

public record ChannelHealthItemView(String channelName, String modelId, long invocations, long successes,
                                    long failures, double successRate, long averageLatencyMs,
                                    String lastSuccessAt, String lastFailureAt) {
}
