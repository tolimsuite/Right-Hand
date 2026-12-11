package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelTaskStateTest {

    private static final ChannelResponse RESULT = new ChannelResponse(null,
            List.of(new GenerationArtifact("file:///out.png", "image/png", Map.of())), List.of(), null,
            ChannelUsage.empty(), Map.of());

    @Test
    void nonTerminalStatesCarryNoResultOrFailure() {
        ChannelTaskState pending = ChannelTaskState.pending();
        assertEquals(ChannelTaskState.Status.PENDING, pending.status());
        assertNull(pending.result());
        assertNull(pending.failureCode());
        assertFalse(pending.isTerminal());

        ChannelTaskState running = ChannelTaskState.running();
        assertEquals(ChannelTaskState.Status.RUNNING, running.status());
        assertNull(running.result());
        assertFalse(running.isTerminal());
    }

    @Test
    void succeededRequiresAResult() {
        ChannelTaskState succeeded = ChannelTaskState.succeeded(RESULT);
        assertEquals(ChannelTaskState.Status.SUCCEEDED, succeeded.status());
        assertEquals(RESULT, succeeded.result());
        assertTrue(succeeded.isTerminal());

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new ChannelTaskState(ChannelTaskState.Status.SUCCEEDED, null, null, null)).errorCode());
        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.SUCCEEDED, RESULT, "PROVIDER_FAILED", null));
        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.SUCCEEDED, RESULT, null, "failed"));
    }

    @Test
    void failedRequiresAStatusCodeAndMessage() {
        ChannelTaskState failed = ChannelTaskState.failed("PROVIDER_TIMEOUT", "provider timed out");
        assertEquals(ChannelTaskState.Status.FAILED, failed.status());
        assertEquals("PROVIDER_TIMEOUT", failed.failureCode());
        assertEquals("provider timed out", failed.failureMessage());
        assertNull(failed.result());
        assertTrue(failed.isTerminal());

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new ChannelTaskState(ChannelTaskState.Status.FAILED, null, null, "failed")).errorCode());
        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.FAILED, null, "provider_timeout", "failed"));
        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.FAILED, RESULT, "PROVIDER_FAILED", "failed"));
    }

    @Test
    void cancelledIsTerminalWithoutAResultOrFailure() {
        ChannelTaskState cancelled = ChannelTaskState.cancelled();
        assertEquals(ChannelTaskState.Status.CANCELLED, cancelled.status());
        assertTrue(cancelled.isTerminal());
        assertNull(cancelled.result());

        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.CANCELLED, RESULT, null, null));
        assertThrows(BizException.class,
                () -> new ChannelTaskState(ChannelTaskState.Status.RUNNING, null, "PROVIDER_FAILED", "failed"));
    }

    @Test
    void rejectsAMissingStatus() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new ChannelTaskState(null, null, null, null)).errorCode());
    }
}
