package cn.tolim.righthand.request.api;

import java.util.List;

public record ChannelView(String channelName, List<ChannelModelView> models) {
}
