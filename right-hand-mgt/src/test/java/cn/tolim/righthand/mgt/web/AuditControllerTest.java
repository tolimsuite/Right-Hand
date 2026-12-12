package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class AuditControllerTest {

    private final StubAuditRepository audit = new StubAuditRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AuditController(audit))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void queryReturnsEventsWithinTheExplicitRange() throws Exception {
        Id eventId = Id.generate();
        audit.events = List.of(new AuditEvent(eventId, "TASK_SUCCEEDED", "user-1",
                Instant.parse("2026-12-12T00:30:00Z"), Map.of("taskId", "task-1")));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit")
                        .param("from", "2026-12-12T00:00:00Z")
                        .param("to", "2026-12-13T00:00:00Z")
                        .param("limit", "25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(25))
                .andExpect(jsonPath("$.items[0].eventId").value(eventId.value()))
                .andExpect(jsonPath("$.items[0].code").value("TASK_SUCCEEDED"))
                .andExpect(jsonPath("$.items[0].actorId").value("user-1"))
                .andExpect(jsonPath("$.items[0].occurredAt").value("2026-12-12T00:30:00Z"))
                .andExpect(jsonPath("$.items[0].details.taskId").value("task-1"));

        assertEquals(new TimeRange(Instant.parse("2026-12-12T00:00:00Z"),
                Instant.parse("2026-12-13T00:00:00Z")), audit.range);
        assertEquals(25, audit.limit);
    }

    @Test
    void queryDefaultsToTheLastDay() throws Exception {
        Instant before = Instant.now();

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(100))
                .andExpect(jsonPath("$.items").isEmpty());

        Instant after = Instant.now();
        assertEquals(Duration.ofHours(24), audit.range.duration());
        assertTrue(!audit.range.endExclusive().isBefore(before) && !audit.range.endExclusive().isAfter(after));
        assertEquals(100, audit.limit);
    }

    @Test
    void queryCapsTheLimitAtFiveHundred() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit").param("limit", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(500));

        assertEquals(500, audit.limit);
    }

    @Test
    void queryRejectsANonPositiveLimit() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void queryRejectsANonNumericLimit() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit").param("limit", "ten"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void queryRejectsAMalformedTimestamp() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit").param("from", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void queryRejectsAnEmptyRange() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/audit")
                        .param("from", "2026-12-12T00:00:00Z")
                        .param("to", "2026-12-12T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class StubAuditRepository implements AuditRepository {

        private final List<AuditEvent> appended = new ArrayList<>();
        private List<AuditEvent> events = List.of();
        private TimeRange range;
        private int limit;

        @Override
        public void append(AuditEvent event) {
            appended.add(event);
        }

        @Override
        public List<AuditEvent> findByTimeRange(TimeRange timeRange, int maxRows) {
            this.range = timeRange;
            this.limit = maxRows;
            return events;
        }
    }
}
