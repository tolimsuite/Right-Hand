package cn.tolim.righthand.domain.audit;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuditEventTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void buildsAuditEvent() {
        AuditEvent event = new AuditEvent(Id.generate(), "TASK_CREATED", "user-1", OCCURRED_AT,
                Map.of("taskId", "abc"));
        assertEquals("TASK_CREATED", event.code());
        assertEquals("abc", event.details().get("taskId"));
    }

    @Test
    void rejectsLowercaseCodes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new AuditEvent(Id.generate(), "task_created", null, OCCURRED_AT, Map.of()))
                        .errorCode());
    }

    @Test
    void rejectsBlankActorButAllowsSystemEvents() {
        assertThrows(BizException.class,
                () -> new AuditEvent(Id.generate(), "TASK_CREATED", " ", OCCURRED_AT, Map.of()));
        assertEquals(null, new AuditEvent(Id.generate(), "TASK_CREATED", null, OCCURRED_AT, Map.of()).actorId());
    }
}
