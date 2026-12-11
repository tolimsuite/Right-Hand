package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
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
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcCanvasTemplateRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final CanvasCodec codec = new CanvasCodec(new ObjectMapper());
    private final JdbcCanvasTemplateRepository repository = new JdbcCanvasTemplateRepository(jdbc, codec);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveSerializesTheSnapshotAndDocument() {
        when(spec.update()).thenReturn(1);
        CanvasTemplate template = template();

        repository.save(template);

        verify(jdbc).sql(contains("insert into canvas_templates"));
        verify(spec).param("templateId", UUID.fromString(template.templateId().value()));
        verify(spec).param("name", "Starter");
        verify(spec).param("description", "A starter board");
        verify(spec).param("category", "general");
        verify(spec).param("documentTitle", "Board");
        verify(spec).param("viewport", codec.viewportToJson(template.document().viewport()));
        verify(spec).param("nodes", codec.nodesToJson(template.snapshot()));
        verify(spec).param("edges", codec.edgesToJson(template.snapshot()));
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void findByIdReturnsTheStoredTemplate() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<CanvasTemplate> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        CanvasTemplate template = template();
        when(query.optional()).thenReturn(Optional.of(template));

        assertEquals(Optional.of(template), repository.findById(template.templateId()));
        verify(spec).param("templateId", UUID.fromString(template.templateId().value()));
    }

    @Test
    void findAllOrdersNewestFirst() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<CanvasTemplate> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        CanvasTemplate template = template();
        when(query.list()).thenReturn(List.of(template));

        assertEquals(List.of(template), repository.findAll(10, 20));
        verify(jdbc).sql(contains("order by created_at desc, template_id desc"));
        verify(spec).param("limit", 10);
        verify(spec).param("offset", 20);
    }

    @Test
    void countReturnsTheTemplateTotal() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Long> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Long.class);
        when(query.single()).thenReturn(4L);

        assertEquals(4L, repository.count());
    }

    @Test
    void deleteReportsWhetherTheTemplateExisted() {
        when(spec.update()).thenReturn(0);

        assertEquals(false, repository.delete(Id.generate()));
        verify(jdbc).sql(contains("delete from canvas_templates"));
    }

    @Test
    void mapTemplateRebuildsTheSnapshotAndDocument() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        CanvasTemplate expected = template();
        when(resultSet.getString("template_id")).thenReturn(expected.templateId().value());
        when(resultSet.getString("name")).thenReturn("Starter");
        when(resultSet.getString("description")).thenReturn("A starter board");
        when(resultSet.getString("category")).thenReturn("general");
        when(resultSet.getString("document_title")).thenReturn("Board");
        when(resultSet.getString("viewport")).thenReturn(codec.viewportToJson(expected.document().viewport()));
        when(resultSet.getString("nodes")).thenReturn(codec.nodesToJson(expected.snapshot()));
        when(resultSet.getString("edges")).thenReturn(codec.edgesToJson(expected.snapshot()));
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        assertEquals(expected, JdbcCanvasTemplateRepository.mapTemplate(resultSet, codec));
    }

    private static CanvasTemplate template() {
        Id templateId = Id.generate();
        Id source = Id.generate();
        Id target = Id.generate();
        return new CanvasTemplate(templateId, "Starter", "A starter board", "general",
                new Canvas(templateId, 0,
                        List.of(new CanvasNode(source, "text", 1, 2, 120, 40, Map.of("content", "hello")),
                                new CanvasNode(target, "image", 5, 6, 80, 80, Map.of())),
                        List.of(new CanvasEdge(Id.generate(), source, target, "connects", Map.of()))),
                new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 1)),
                CREATED_AT);
    }
}
