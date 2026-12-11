package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcCanvasDocumentRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final CanvasCodec codec = new CanvasCodec(new ObjectMapper());
    private final JdbcCanvasDocumentRepository repository = new JdbcCanvasDocumentRepository(jdbc, codec);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void findByCanvasIdReturnsTheStoredDocument() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<CanvasDocument> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        CanvasDocument document = new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 1));
        when(query.optional()).thenReturn(Optional.of(document));

        assertEquals(Optional.of(document), repository.findByCanvasId(Id.generate()));
    }

    @Test
    void mapDocumentReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("title")).thenReturn("Board");
        when(resultSet.getString("viewport")).thenReturn("{\"x\":1,\"y\":2,\"zoom\":3}");

        CanvasDocument document = JdbcCanvasDocumentRepository.mapDocument(resultSet, codec);

        assertEquals("Board", document.title());
        assertEquals(Map.of("x", 1, "y", 2, "zoom", 3), document.viewport());
    }

    @Test
    void mapDocumentKeepsAMissingTitle() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("viewport")).thenReturn("{\"x\":0,\"y\":0,\"zoom\":1}");

        assertNull(JdbcCanvasDocumentRepository.mapDocument(resultSet, codec).title());
    }

    @Test
    void saveWritesTheDocumentAgainstTheExpectedVersion() {
        when(spec.update()).thenReturn(1);
        Id canvasId = Id.generate();

        repository.save(canvasId, CanvasDocument.empty(), 3);

        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("expectedVersion", 3L);
    }

    @Test
    void saveInsertsWhenNoVersionIsExpected() {
        when(spec.update()).thenReturn(1);
        Id canvasId = Id.generate();

        repository.save(canvasId, CanvasDocument.empty(), -1);

        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("title", (Object) null);
    }

    @Test
    void saveRejectsAStaleVersion() {
        JdbcClient.MappedQuerySpec<Boolean> exists = stubBooleanQuery(true);
        when(spec.update()).thenReturn(0);
        when(spec.query(Boolean.class)).thenReturn(exists);

        assertEquals(CommunalErrorCode.CONFLICT, assertThrows(BizException.class,
                () -> repository.save(Id.generate(), CanvasDocument.empty(), 3)).errorCode());
    }

    @Test
    void saveRejectsAnUnknownCanvas() {
        JdbcClient.MappedQuerySpec<Boolean> exists = stubBooleanQuery(false);
        when(spec.update()).thenReturn(0);
        when(spec.query(Boolean.class)).thenReturn(exists);

        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> repository.save(Id.generate(), CanvasDocument.empty(), 3)).errorCode());
    }

    private static JdbcClient.MappedQuerySpec<Boolean> stubBooleanQuery(boolean exists) {
        JdbcClient.MappedQuerySpec<Boolean> query = mock(JdbcClient.MappedQuerySpec.class);
        when(query.single()).thenReturn(exists);
        return query;
    }
}
