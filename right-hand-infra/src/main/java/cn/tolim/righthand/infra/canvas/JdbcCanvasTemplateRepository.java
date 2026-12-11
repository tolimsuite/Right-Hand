package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.domain.canvas.CanvasTemplateRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcCanvasTemplateRepository implements CanvasTemplateRepository {

    private static final String COLUMNS =
            "template_id, name, description, category, document_title, viewport, nodes, edges, created_at";

    private final JdbcClient jdbc;
    private final CanvasCodec codec;

    public JdbcCanvasTemplateRepository(JdbcClient jdbc, CanvasCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public void save(CanvasTemplate template) {
        Validate.notNull(template, "template");
        jdbc.sql("""
                        insert into canvas_templates (template_id, name, description, category, document_title,
                                                      viewport, nodes, edges, created_at)
                        values (:templateId, :name, :description, :category, :documentTitle,
                                cast(:viewport as jsonb), cast(:nodes as jsonb), cast(:edges as jsonb), :createdAt)
                        """)
                .param("templateId", UUID.fromString(template.templateId().value()))
                .param("name", template.name())
                .param("description", template.description())
                .param("category", template.category())
                .param("documentTitle", template.document().title())
                .param("viewport", codec.viewportToJson(template.document().viewport()))
                .param("nodes", codec.nodesToJson(template.snapshot()))
                .param("edges", codec.edgesToJson(template.snapshot()))
                .param("createdAt", template.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<CanvasTemplate> findById(Id templateId) {
        Validate.notNull(templateId, "templateId");
        return jdbc.sql("select " + COLUMNS + " from canvas_templates where template_id = :templateId")
                .param("templateId", UUID.fromString(templateId.value()))
                .query((resultSet, rowNumber) -> mapTemplate(resultSet, codec))
                .optional();
    }

    @Override
    public List<CanvasTemplate> findAll(int limit, int offset) {
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from canvas_templates"
                        + " order by created_at desc, template_id desc limit :limit offset :offset")
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapTemplate(resultSet, codec))
                .list();
    }

    @Override
    public long count() {
        return jdbc.sql("select count(*) from canvas_templates").query(Long.class).single();
    }

    @Override
    public boolean delete(Id templateId) {
        Validate.notNull(templateId, "templateId");
        return jdbc.sql("delete from canvas_templates where template_id = :templateId")
                .param("templateId", UUID.fromString(templateId.value()))
                .update() > 0;
    }

    static CanvasTemplate mapTemplate(ResultSet resultSet, CanvasCodec codec) throws SQLException {
        Id templateId = Id.of(resultSet.getString("template_id"));
        return new CanvasTemplate(
                templateId,
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getString("category"),
                new Canvas(templateId, 0,
                        codec.nodesFromJson(resultSet.getString("nodes")),
                        codec.edgesFromJson(resultSet.getString("edges"))),
                new CanvasDocument(resultSet.getString("document_title"),
                        codec.viewportFromJson(resultSet.getString("viewport"))),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
