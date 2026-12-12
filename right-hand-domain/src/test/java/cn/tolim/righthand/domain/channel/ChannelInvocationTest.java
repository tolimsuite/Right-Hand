package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelInvocationTest {

    private static final Id INVOCATION_ID = Id.generate();
    private static final Id TASK_ID = Id.generate();
    private static final Instant AT = Instant.parse("2026-12-12T00:00:00Z");

    @Test
    void successfulInvocationCarriesNoErrorCode() {
        ChannelInvocation invocation = new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, 120L, null, AT);

        assertEquals("openai", invocation.channelName());
        assertEquals("gpt-image-1", invocation.modelId());
        assertEquals(ChannelCapability.IMAGE, invocation.capability());
        assertEquals(120L, invocation.latencyMs());
        assertNull(invocation.errorCode());
        assertEquals(AT, invocation.createdAt());
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, 120L, "PROVIDER_ERROR", AT));
    }

    @Test
    void failedInvocationRequiresAnUpperCaseErrorCode() {
        ChannelInvocation invocation = new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, false, 0L, "PROVIDER_TIMEOUT", AT);

        assertEquals("PROVIDER_TIMEOUT", invocation.errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                        ChannelCapability.IMAGE, TASK_ID, false, 0L, null, AT)).errorCode());
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, false, 0L, "provider_timeout", AT));
    }

    @Test
    void rejectsMissingOrNegativeFields() {
        assertThrows(BizException.class, () -> new ChannelInvocation(null, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, 0L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, " ", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, 0L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", null,
                ChannelCapability.IMAGE, TASK_ID, true, 0L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                null, TASK_ID, true, 0L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, null, true, 0L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, -1L, null, AT));
        assertThrows(BizException.class, () -> new ChannelInvocation(INVOCATION_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, TASK_ID, true, 0L, null, null));
    }
}
