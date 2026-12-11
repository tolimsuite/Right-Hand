package cn.tolim.righthand.plugin;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelGatewayRouterTest {

    private static final Channel CHANNEL = new Channel(Id.generate(), "demo", true,
            List.of(new ChannelModel("m", ChannelCapability.VIDEO)));

    @Test
    void routesToTheFirstSupportingGateway() {
        ChannelGatewayRouter router = new ChannelGatewayRouter(List.of(
                new StubGateway(ChannelCapability.IMAGE, "skipped"),
                new StubGateway(ChannelCapability.VIDEO, "video")));
        assertTrue(router.supports(ChannelCapability.VIDEO));
        assertFalse(router.supports(ChannelCapability.LLM));
        assertEquals("video",
                router.invoke(ChannelCapability.VIDEO, CHANNEL, ChannelRequest.of("p")).output());
    }

    @Test
    void failsWhenNoGatewaySupportsTheCapability() {
        ChannelGatewayRouter router = new ChannelGatewayRouter(List.of());
        assertFalse(router.supports(ChannelCapability.IMAGE));
        BizException exception = assertThrows(BizException.class,
                () -> router.invoke(ChannelCapability.IMAGE, CHANNEL, ChannelRequest.of("p")));
        assertEquals(PluginErrorCode.NO_GATEWAY, exception.errorCode());
        assertEquals("PLUGIN_4000", exception.code());
    }

    private static final class StubGateway implements ChannelGateway {

        private final ChannelCapability supported;
        private final String output;

        private StubGateway(ChannelCapability supported, String output) {
            this.supported = supported;
            this.output = output;
        }

        @Override
        public boolean supports(ChannelCapability capability) {
            return capability == supported;
        }

        @Override
        public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
            return ChannelResponse.ofText(output);
        }
    }
}
