package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class JdbcAuditRepository implements AuditRepository {

    private static final TypeReference<Map<String, Object>> DETAILS_TYPE = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public JdbcAuditRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    @Override
    public void append(AuditEvent event) {
        Validate.notNull(event, "event");
        jdbc.sql("""
                        insert into audit_events (event_id, code, actor_id, occurred_at, details)
                        values (:eventId, :code, :actorId, :occurredAt, cast(:details as jsonb))
                        """)
                .param("eventId", UUID.fromString(event.eventId().value()))
                .param("code", event.code())
                .param("actorId", event.actorId())
                .param("occurredAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .param("details", writeDetails(event.details()))
                .update();
    }

    @Override
    public List<AuditEvent> findByTimeRange(TimeRange range, int limit) {
        Validate.notNull(range, "range");
        Validate.isTrue(limit > 0, CommunalErrorCode.INVALID_ARGUMENT, "limit");
        return jdbc.sql("""
                        select event_id, code, actor_id, occurred_at, details
                        from audit_events
                        where occurred_at >= :start and occurred_at < :end
                        order by occurred_at desc
                        limit :limit
                        """)
                .param("start", range.startInclusive().atOffset(ZoneOffset.UTC))
                .param("end", range.endExclusive().atOffset(ZoneOffset.UTC))
                .param("limit", limit)
                .query((resultSet, rowNumber) -> mapEvent(resultSet, mapper))
                .list();
    }

    static AuditEvent mapEvent(ResultSet resultSet, ObjectMapper mapper) throws SQLException {
        return new AuditEvent(
                Id.of(resultSet.getString("event_id")),
                resultSet.getString("code"),
                resultSet.getString("actor_id"),
                resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                readDetails(resultSet.getString("details"), mapper));
    }

    private String writeDetails(Map<String, Object> details) {
        try {
            return mapper.writeValueAsString(details);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static Map<String, Object> readDetails(String json, ObjectMapper mapper) {
        try {
            return mapper.readValue(json, DETAILS_TYPE);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
