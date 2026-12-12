package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcCanvasRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final CanvasCodec codec = new CanvasCodec(new ObjectMapper());
    private final JdbcCanvasRepository repository = new JdbcCanvasRepository(jdbc, codec);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    private static Canvas canvas(long version) {
        return new Canvas(Id.generate(), version, List.of(), List.of());
    }

    @Test
    void findByIdReturnsMappedCanvas() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Canvas> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        Canvas canvas = canvas(2);
        when(query.optional()).thenReturn(Optional.of(canvas));
        assertEquals(Optional.of(canvas), repository.findById(canvas.id()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void existsReturnsTrueForAStoredCanvasWithoutReadingItsNodes() {
        Id canvasId = Id.generate();
        JdbcClient.MappedQuerySpec<Boolean> query = mock(JdbcClient.MappedQuerySpec.class);
        when(query.single()).thenReturn(true);
        doReturn(query).when(spec).query(Boolean.class);

        assertTrue(repository.exists(canvasId));

        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).sql(sql.capture());
        assertTrue(sql.getValue().contains("select exists"), sql.getValue());
        assertFalse(sql.getValue().contains("nodes"), sql.getValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    void existsReturnsFalseForAMissingCanvas() {
        JdbcClient.MappedQuerySpec<Boolean> query = mock(JdbcClient.MappedQuerySpec.class);
        when(query.single()).thenReturn(false);
        doReturn(query).when(spec).query(Boolean.class);

        assertFalse(repository.exists(Id.generate()));
    }

    @Test
    void mapCanvasReadsRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id canvasId = Id.generate();
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getLong("version")).thenReturn(5L);
        when(resultSet.getString("nodes")).thenReturn("[]");
        when(resultSet.getString("edges")).thenReturn("[]");
        Canvas canvas = JdbcCanvasRepository.mapCanvas(resultSet, codec);
        assertEquals(canvasId, canvas.id());
        assertEquals(5, canvas.version());
        assertEquals(List.of(), canvas.nodes());
    }

    @Test
    void saveInsertsNewCanvas() {
        when(spec.update()).thenReturn(1);
        Canvas canvas = canvas(1);
        repository.save(canvas, -1);
        verify(spec).update();
        verify(spec).param("canvasId", UUID.fromString(canvas.id().value()));
        verify(spec).param("version", 1L);
    }

    @Test
    void saveRejectsInsertConflict() {
        when(spec.update()).thenReturn(0);
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> repository.save(canvas(1), -1)).errorCode());
    }

    @Test
    void saveRejectsStaleVersion() {
        when(spec.update()).thenReturn(0);
        assertEquals(CommunalErrorCode.CONFLICT,
                assertThrows(BizException.class, () -> repository.save(canvas(2), 1)).errorCode());
        verify(spec).param("expectedVersion", 1L);
    }

    @Test
    void findAllReturnsMappedCanvases() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Canvas> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        Canvas canvas = canvas(3);
        when(query.list()).thenReturn(List.of(canvas));

        assertEquals(List.of(canvas), repository.findAll(20, 40));
        verify(spec).param("limit", 20);
        verify(spec).param("offset", 40);
    }

    @Test
    void findAllRejectsNonPositiveLimit() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(0, 0)).errorCode());
    }

    @Test
    void findAllRejectsNegativeOffset() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(10, -1)).errorCode());
    }

    @Test
    void countReturnsTheStoredTotal() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Long> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Long.class);
        when(query.single()).thenReturn(4L);

        assertEquals(4, repository.count());
    }

    @Test
    void deleteRemovesTheCanvasRow() {
        when(spec.update()).thenReturn(1);

        repository.delete(Id.generate());

        verify(spec).update();
    }
}
