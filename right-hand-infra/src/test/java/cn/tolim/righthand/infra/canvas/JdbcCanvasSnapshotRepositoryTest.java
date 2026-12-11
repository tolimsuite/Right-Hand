package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcCanvasSnapshotRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final CanvasCodec codec = new CanvasCodec(new ObjectMapper());
    private final JdbcCanvasSnapshotRepository repository = new JdbcCanvasSnapshotRepository(jdbc, codec);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    private static Canvas canvas(long version) {
        Id first = Id.generate();
        Id second = Id.generate();
        CanvasNode node = new CanvasNode(first, "text", 1, 2, 120, 40, Map.of("content", "hello"));
        CanvasNode target = new CanvasNode(second, "image", 5, 6, 80, 80, Map.of());
        CanvasEdge edge = new CanvasEdge(Id.generate(), first, second, "connects", Map.of());
        return new Canvas(Id.generate(), version, List.of(node, target), List.of(edge));
    }

    @Test
    void saveWritesStateAndParameters() throws Exception {
        when(spec.update()).thenReturn(1);
        Canvas canvas = canvas(4);
        Instant takenAt = Instant.parse("2026-01-02T03:04:05Z");
        ArgumentCaptor<Object> state = ArgumentCaptor.forClass(Object.class);

        repository.save(canvas, takenAt);

        verify(spec).param(eq("snapshotId"), any(UUID.class));
        verify(spec).param("canvasId", UUID.fromString(canvas.id().value()));
        verify(spec).param("version", 4L);
        verify(spec).param(eq("state"), state.capture());
        verify(spec).param("takenAt", takenAt.atOffset(ZoneOffset.UTC));
        verify(spec).update();
        JsonNode tree = new ObjectMapper().readTree((String) state.getValue());
        assertEquals(2, tree.get("nodes").size());
        assertEquals(1, tree.get("edges").size());
    }

    @SuppressWarnings("unchecked")
    @Test
    void recentMapsSnapshotRows() throws Exception {
        JdbcClient.MappedQuerySpec<Canvas> query = mock(JdbcClient.MappedQuerySpec.class);
        ArgumentCaptor<RowMapper<Canvas>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        doReturn(query).when(spec).query(mapper.capture());
        Id canvasId = Id.generate();
        when(query.list()).thenReturn(List.of(canvas(2)));

        List<Canvas> result = repository.recent(canvasId, 5);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getLong("version")).thenReturn(2L);
        when(resultSet.getString("nodes")).thenReturn("[]");
        when(resultSet.getString("edges")).thenReturn("[]");
        Canvas mapped = mapper.getValue().mapRow(resultSet, 0);

        assertEquals(1, result.size());
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("limit", 5);
        assertEquals(canvasId, mapped.id());
        assertEquals(2, mapped.version());
        assertTrue(mapped.nodes().isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void latestTakenAtMapsTimestamp() throws Exception {
        JdbcClient.MappedQuerySpec<Instant> query = mock(JdbcClient.MappedQuerySpec.class);
        ArgumentCaptor<RowMapper<Instant>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        doReturn(query).when(spec).query(mapper.capture());
        Instant takenAt = Instant.parse("2026-01-02T03:04:05Z");
        when(query.optional()).thenReturn(Optional.of(takenAt));
        Id canvasId = Id.generate();

        Optional<Instant> latest = repository.latestTakenAt(canvasId);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getObject("taken_at", OffsetDateTime.class))
                .thenReturn(takenAt.atOffset(ZoneOffset.UTC));

        assertEquals(Optional.of(takenAt), latest);
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        assertEquals(takenAt, mapper.getValue().mapRow(resultSet, 0));
    }

    @Test
    void rejectsNonPositiveLimit() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.recent(Id.generate(), 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.list(Id.generate(), 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.prune(Id.generate(), 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findByVersion(Id.generate(), -1)).errorCode());
    }

    @SuppressWarnings("unchecked")
    @Test
    void findByVersionMapsTheSnapshotState() throws Exception {
        JdbcClient.MappedQuerySpec<Canvas> query = mock(JdbcClient.MappedQuerySpec.class);
        ArgumentCaptor<RowMapper<Canvas>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        doReturn(query).when(spec).query(mapper.capture());
        when(query.optional()).thenReturn(Optional.of(canvas(6)));
        Id canvasId = Id.generate();

        Optional<Canvas> found = repository.findByVersion(canvasId, 6);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getLong("version")).thenReturn(6L);
        when(resultSet.getString("nodes")).thenReturn("[]");
        when(resultSet.getString("edges")).thenReturn("[]");
        Canvas mapped = mapper.getValue().mapRow(resultSet, 0);

        assertTrue(found.isPresent());
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("version", 6L);
        assertEquals(canvasId, mapped.id());
        assertEquals(6, mapped.version());
        assertTrue(mapped.edges().isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void findByVersionReturnsEmptyWhenNoSnapshotMatches() {
        JdbcClient.MappedQuerySpec<Canvas> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.empty());

        assertTrue(repository.findByVersion(Id.generate(), 3).isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void listMapsSnapshotMetadata() throws Exception {
        JdbcClient.MappedQuerySpec<CanvasSnapshotMeta> query = mock(JdbcClient.MappedQuerySpec.class);
        ArgumentCaptor<RowMapper<CanvasSnapshotMeta>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        doReturn(query).when(spec).query(mapper.capture());
        Id canvasId = Id.generate();
        Instant takenAt = Instant.parse("2026-01-02T03:04:05Z");
        CanvasSnapshotMeta meta = new CanvasSnapshotMeta(canvasId, 7, takenAt);
        when(query.list()).thenReturn(List.of(meta));

        List<CanvasSnapshotMeta> result = repository.list(canvasId, 20);
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getLong("version")).thenReturn(7L);
        when(resultSet.getObject("taken_at", OffsetDateTime.class))
                .thenReturn(takenAt.atOffset(ZoneOffset.UTC));
        CanvasSnapshotMeta mapped = mapper.getValue().mapRow(resultSet, 0);

        assertEquals(List.of(meta), result);
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("limit", 20);
        assertEquals(meta, mapped);
    }

    @Test
    void pruneDeletesEverythingBeyondTheNewestEntries() {
        when(spec.update()).thenReturn(2);
        Id canvasId = Id.generate();

        repository.prune(canvasId, 20);

        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("keep", 20);
        verify(spec).update();
    }
}
