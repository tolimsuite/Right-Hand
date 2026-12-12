package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SseEventTypeTest {

    @Test
    void wireCodesMatchTheFrozenContract() {
        assertEquals(List.of("task.snapshot", "task.status", "task.progress", "task.delta",
                        "task.result", "task.error"),
                Arrays.stream(SseEventType.values()).map(SseEventType::code).toList());
    }

    @Test
    void resolvesCodesAndRejectsUnknownOnes() {
        assertSame(SseEventType.TASK_SNAPSHOT, SseEventType.fromCode("task.snapshot"));
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> SseEventType.fromCode("task.unknown")).errorCode());
    }
}
