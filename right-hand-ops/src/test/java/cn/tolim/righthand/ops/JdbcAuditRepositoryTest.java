package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.domain.audit.AuditEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcAuditRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final JdbcAuditRepository repository = new JdbcAuditRepository(jdbc, mapper);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void appendWritesTheEvent() {
        when(spec.update()).thenReturn(1);
        Id eventId = Id.generate();
        Instant occurredAt = Instant.parse("2026-12-11T00:00:00Z");
        AuditEvent event = new AuditEvent(eventId, "TASK_SUCCEEDED", "user-1", occurredAt,
                Map.of("taskId", "t-1"));

        repository.append(event);

        verify(spec).param("eventId", UUID.fromString(eventId.value()));
        verify(spec).param("code", "TASK_SUCCEEDED");
        verify(spec).param("actorId", "user-1");
        verify(spec).param("occurredAt", occurredAt.atOffset(ZoneOffset.UTC));
        verify(spec).param("details", "{\"taskId\":\"t-1\"}");
        verify(spec).update();
    }

    @Test
    void mapEventReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id eventId = Id.generate();
        Instant occurredAt = Instant.parse("2026-12-11T00:00:00Z");
        when(resultSet.getString("event_id")).thenReturn(eventId.value());
        when(resultSet.getString("code")).thenReturn("TASK_SUCCEEDED");
        when(resultSet.getString("actor_id")).thenReturn("user-1");
        when(resultSet.getObject("occurred_at", OffsetDateTime.class))
                .thenReturn(occurredAt.atOffset(ZoneOffset.UTC));
        when(resultSet.getString("details")).thenReturn("{\"taskId\":\"t-1\"}");

        AuditEvent event = JdbcAuditRepository.mapEvent(resultSet, mapper);

        assertEquals(eventId, event.eventId());
        assertEquals("TASK_SUCCEEDED", event.code());
        assertEquals("user-1", event.actorId());
        assertEquals(occurredAt, event.occurredAt());
        assertEquals(Map.of("taskId", "t-1"), event.details());
    }

    @Test
    void mapEventRejectsMalformedDetails() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("event_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("code")).thenReturn("TASK_SUCCEEDED");
        when(resultSet.getObject("occurred_at", OffsetDateTime.class))
                .thenReturn(Instant.parse("2026-12-11T00:00:00Z").atOffset(ZoneOffset.UTC));
        when(resultSet.getString("details")).thenReturn("{bad");

        BizException exception = assertThrows(BizException.class,
                () -> JdbcAuditRepository.mapEvent(resultSet, mapper));

        assertEquals(CommunalErrorCode.INTERNAL_ERROR, exception.errorCode());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByTimeRangeMapsRowsAndPassesTheBounds() {
        AuditEvent event = new AuditEvent(Id.generate(), "TASK_SUCCEEDED", "user-1",
                Instant.parse("2026-12-11T00:00:00Z"), Map.of());
        JdbcClient.MappedQuerySpec<AuditEvent> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(event));
        TimeRange range = new TimeRange(Instant.parse("2026-12-10T00:00:00Z"),
                Instant.parse("2026-12-12T00:00:00Z"));

        assertEquals(List.of(event), repository.findByTimeRange(range, 25));

        verify(spec).param("start", range.startInclusive().atOffset(ZoneOffset.UTC));
        verify(spec).param("end", range.endExclusive().atOffset(ZoneOffset.UTC));
        verify(spec).param("limit", 25);
    }

    @Test
    void findByTimeRangeRejectsANonPositiveLimit() {
        TimeRange range = new TimeRange(Instant.parse("2026-12-10T00:00:00Z"),
                Instant.parse("2026-12-12T00:00:00Z"));

        BizException exception = assertThrows(BizException.class,
                () -> repository.findByTimeRange(range, 0));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verifyNoInteractions(jdbc);
    }
}
