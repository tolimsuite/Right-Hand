package cn.tolim.righthand.request.dto;

import java.util.List;

public record ChannelView(String channelName, List<ChannelModelView> models) {
}
