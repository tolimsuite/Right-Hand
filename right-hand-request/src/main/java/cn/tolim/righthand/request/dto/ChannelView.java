package cn.tolim.righthand.request.dto;

import java.util.List;

public record ChannelView(String channelId, String channelName, boolean enabled, List<ChannelModelView> models) {
}
