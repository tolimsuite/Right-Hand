package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public final class JdbcCanvasDocumentRepository implements CanvasDocumentRepository {

    private final JdbcClient jdbc;
    private final CanvasCodec codec;

    public JdbcCanvasDocumentRepository(JdbcClient jdbc, CanvasCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select title, viewport from canvases where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapDocument(resultSet, codec))
                .optional();
    }

    @Override
    public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(document, "document");
        String viewport = codec.viewportToJson(document.viewport());
        int updated = expectedVersion < 0
                ? jdbc.sql("""
                                update canvases
                                set title = cast(:title as text), viewport = cast(:viewport as jsonb), updated_at = now()
                                where canvas_id = :canvasId
                                """)
                        .param("canvasId", UUID.fromString(canvasId.value()))
                        .param("title", document.title())
                        .param("viewport", viewport)
                        .update()
                : jdbc.sql("""
                                update canvases
                                set title = cast(:title as text), viewport = cast(:viewport as jsonb), updated_at = now()
                                where canvas_id = :canvasId and version = :expectedVersion
                                """)
                        .param("canvasId", UUID.fromString(canvasId.value()))
                        .param("title", document.title())
                        .param("viewport", viewport)
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new BizException(exists(canvasId) ? CommunalErrorCode.CONFLICT : CommunalErrorCode.NOT_FOUND,
                    canvasId.value());
        }
    }

    private boolean exists(Id canvasId) {
        return jdbc.sql("select exists(select 1 from canvases where canvas_id = :canvasId)")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query(Boolean.class)
                .single();
    }

    static CanvasDocument mapDocument(ResultSet resultSet, CanvasCodec codec) throws SQLException {
        return new CanvasDocument(resultSet.getString("title"),
                codec.viewportFromJson(resultSet.getString("viewport")));
    }
}
