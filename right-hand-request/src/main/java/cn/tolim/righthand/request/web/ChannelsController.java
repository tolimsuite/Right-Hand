package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.request.api.ChannelModelView;
import cn.tolim.righthand.request.api.ChannelView;
import cn.tolim.righthand.request.api.ChannelsView;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(ApiRoutes.CHANNELS)
public class ChannelsController {

    private final ChannelGatewayHolder channelGatewayHolder;

    public ChannelsController(ChannelGatewayHolder channelGatewayHolder) {
        this.channelGatewayHolder = Validate.notNull(channelGatewayHolder, "channelGatewayHolder");
    }

    @GetMapping
    public ChannelsView list() {
        return view(channelGatewayHolder.capabilities());
    }

    @PostMapping("/reload")
    public ChannelsView reload() {
        channelGatewayHolder.refresh();
        return view(channelGatewayHolder.capabilities());
    }

    private static ChannelsView view(Map<String, List<ChannelModel>> capabilities) {
        return new ChannelsView(capabilities.entrySet().stream()
                .map(entry -> new ChannelView(entry.getKey(), entry.getValue().stream()
                        .map(model -> new ChannelModelView(model.modelId(), model.capability().code()))
                        .toList()))
                .toList());
    }
}
