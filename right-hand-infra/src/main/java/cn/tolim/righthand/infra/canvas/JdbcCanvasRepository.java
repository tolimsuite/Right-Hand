package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public final class JdbcCanvasRepository implements CanvasRepository {

    private final JdbcClient jdbc;
    private final CanvasCodec codec;

    public JdbcCanvasRepository(JdbcClient jdbc, CanvasCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public Optional<Canvas> findById(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select canvas_id, version, nodes, edges from canvases where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapCanvas(resultSet, codec))
                .optional();
    }

    @Override
    public void save(Canvas canvas, long expectedVersion) {
        Validate.notNull(canvas, "canvas");
        String nodes = codec.nodesToJson(canvas);
        String edges = codec.edgesToJson(canvas);
        if (expectedVersion < 0) {
            int inserted = jdbc.sql("""
                            insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                            values (:canvasId, :version, cast(:nodes as jsonb), cast(:edges as jsonb), now(), now())
                            on conflict (canvas_id) do nothing
                            """)
                    .param("canvasId", UUID.fromString(canvas.id().value()))
                    .param("version", canvas.version())
                    .param("nodes", nodes)
                    .param("edges", edges)
                    .update();
            if (inserted == 0) {
                throw new BizException(CommunalErrorCode.CONFLICT, canvas.id().value());
            }
            return;
        }
        int updated = jdbc.sql("""
                        update canvases
                        set version = :version, nodes = cast(:nodes as jsonb), edges = cast(:edges as jsonb),
                            updated_at = now()
                        where canvas_id = :canvasId and version = :expectedVersion
                        """)
                .param("canvasId", UUID.fromString(canvas.id().value()))
                .param("version", canvas.version())
                .param("nodes", nodes)
                .param("edges", edges)
                .param("expectedVersion", expectedVersion)
                .update();
        if (updated == 0) {
            throw new BizException(CommunalErrorCode.CONFLICT, canvas.id().value());
        }
    }

    static Canvas mapCanvas(ResultSet resultSet, CanvasCodec codec) throws SQLException {
        return new Canvas(
                Id.of(resultSet.getString("canvas_id")),
                resultSet.getLong("version"),
                codec.nodesFromJson(resultSet.getString("nodes")),
                codec.edgesFromJson(resultSet.getString("edges")));
    }
}
