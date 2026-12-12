package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcEditLeaseRepositoryTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-12-11T00:00:30Z");
    private static final String TOKEN = "11111111-1111-1111-1111-111111111111";

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcEditLeaseRepository repository = new JdbcEditLeaseRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void findReturnsTheStoredLease() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<LeaseRecord> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, EXPIRES_AT);
        when(query.optional()).thenReturn(Optional.of(lease));

        assertEquals(Optional.of(lease), repository.find(lease.canvasId(), lease.nodeId()));
    }

    @Test
    void findByTokenLooksTheLeaseUpByItsToken() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<LeaseRecord> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, EXPIRES_AT);
        when(query.optional()).thenReturn(Optional.of(lease));

        assertEquals(Optional.of(lease), repository.findByToken(TOKEN));
        verify(spec).param("token", TOKEN);
    }

    @Test
    void findByTokenRejectsABlankToken() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findByToken(" ")).errorCode());
    }

    @Test
    void findByCanvasReturnsEveryLease() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<LeaseRecord> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, EXPIRES_AT);
        when(query.list()).thenReturn(List.of(lease));

        assertEquals(List.of(lease), repository.findByCanvas(lease.canvasId()));
    }

    @Test
    void saveUpsertsTheLease() {
        when(spec.update()).thenReturn(1);
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, EXPIRES_AT);

        repository.save(lease);

        verify(spec).param("canvasId", UUID.fromString(lease.canvasId().value()));
        verify(spec).param("nodeId", UUID.fromString(lease.nodeId().value()));
        verify(spec).param("holder", "session-a");
        verify(spec).param("token", TOKEN);
        verify(spec).param("expiresAt", EXPIRES_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void deleteRemovesTheLease() {
        when(spec.update()).thenReturn(1);

        repository.delete(Id.generate(), Id.generate());

        verify(spec).update();
    }

    @Test
    void mapLeaseReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id canvasId = Id.generate();
        Id nodeId = Id.generate();
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getString("node_id")).thenReturn(nodeId.value());
        when(resultSet.getString("holder")).thenReturn("session-a");
        when(resultSet.getString("token")).thenReturn(TOKEN);
        when(resultSet.getObject("expires_at", OffsetDateTime.class))
                .thenReturn(EXPIRES_AT.atOffset(ZoneOffset.UTC));

        assertEquals(new LeaseRecord(canvasId, nodeId, "session-a", TOKEN, EXPIRES_AT),
                JdbcEditLeaseRepository.mapLease(resultSet));
    }

    @Test
    void findRejectsAMissingNode() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.find(Id.generate(), null)).errorCode());
    }
}
