package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelInvocationUsageTest {

    @Test
    void usageGroupsInvocationsByChannelAndCapability() {
        ChannelInvocationUsage usage = new ChannelInvocationUsage("openai", ChannelCapability.VIDEO, 2, 1, 1, 640L);

        assertEquals("openai", usage.channelName());
        assertEquals(ChannelCapability.VIDEO, usage.capability());
        assertEquals(2, usage.invocations());
        assertEquals(1, usage.successes());
        assertEquals(1, usage.failures());
        assertEquals(640L, usage.averageLatencyMs());
    }

    @Test
    void rejectsCountsThatDoNotAddUp() {
        assertThrows(BizException.class,
                () -> new ChannelInvocationUsage("openai", ChannelCapability.VIDEO, 2, 2, 1, 0L));
        assertThrows(BizException.class,
                () -> new ChannelInvocationUsage(" ", ChannelCapability.VIDEO, 1, 1, 0, 0L));
        assertThrows(BizException.class, () -> new ChannelInvocationUsage("openai", null, 1, 1, 0, 0L));
        assertThrows(BizException.class,
                () -> new ChannelInvocationUsage("openai", ChannelCapability.VIDEO, 1, 1, 0, -1L));
    }
}
