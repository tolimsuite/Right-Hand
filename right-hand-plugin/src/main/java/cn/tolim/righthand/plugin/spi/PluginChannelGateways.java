package cn.tolim.righthand.plugin.spi;

import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.cuckoo4j.Cuckoo4jChannelGateway;
import cn.tolim.righthand.plugin.cuckoo4j.Cuckoo4jEmbeddingGateway;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

public final class PluginChannelGateways {

    private PluginChannelGateways() {
    }

    public static ChannelGatewayRouter load() {
        return new ChannelGatewayRouter(spiGateways());
    }

    public static ChannelGatewayRouter load(Cuckoo4j cuckoo) {
        Validate.notNull(cuckoo, "cuckoo");
        List<ChannelGateway> gateways = new ArrayList<>();
        gateways.add(new Cuckoo4jChannelGateway(cuckoo));
        gateways.add(new Cuckoo4jEmbeddingGateway(cuckoo));
        gateways.addAll(spiGateways());
        return new ChannelGatewayRouter(gateways);
    }

    private static List<ChannelGateway> spiGateways() {
        return ServiceLoader.load(ChannelGatewayProvider.class)
                .stream()
                .map(ServiceLoader.Provider::get)
                .map(ChannelGatewayProvider::gateway)
                .toList();
    }
}
