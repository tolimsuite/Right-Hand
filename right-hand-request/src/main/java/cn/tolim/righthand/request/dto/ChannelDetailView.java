package cn.tolim.righthand.request.dto;

import java.util.List;

public record ChannelDetailView(String channelId, String channelName, boolean enabled,
                                List<ChannelModelConfigView> models) {
}
