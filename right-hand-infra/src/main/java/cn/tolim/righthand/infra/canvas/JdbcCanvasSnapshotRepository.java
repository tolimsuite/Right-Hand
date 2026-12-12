// Ported from open-ai-canvas (MIT), backend/internal/canvas/canvas_history.go
package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasSnapshot;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcCanvasSnapshotRepository implements CanvasSnapshotRepository {

    private final JdbcClient jdbc;
    private final CanvasCodec codec;

    public JdbcCanvasSnapshotRepository(JdbcClient jdbc, CanvasCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public void save(Canvas canvas, CanvasDocument document, Instant takenAt) {
        Validate.notNull(canvas, "canvas");
        Validate.notNull(document, "document");
        Validate.notNull(takenAt, "takenAt");
        jdbc.sql("""
                        insert into canvas_snapshots (snapshot_id, canvas_id, version, state, document, taken_at)
                        values (:snapshotId, :canvasId, :version, cast(:state as jsonb),
                                cast(:document as jsonb), :takenAt)
                        """)
                .param("snapshotId", UUID.randomUUID())
                .param("canvasId", UUID.fromString(canvas.id().value()))
                .param("version", canvas.version())
                .param("state", stateJson(canvas))
                .param("document", codec.documentToJson(document))
                .param("takenAt", takenAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<Canvas> recent(Id canvasId, int limit) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        return jdbc.sql("""
                        select version, state -> 'nodes' as nodes, state -> 'edges' as edges
                        from canvas_snapshots
                        where canvas_id = :canvasId
                        order by taken_at desc
                        limit :limit
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", limit)
                .query((resultSet, rowNumber) -> new Canvas(
                        canvasId,
                        resultSet.getLong("version"),
                        codec.nodesFromJson(resultSet.getString("nodes")),
                        codec.edgesFromJson(resultSet.getString("edges"))))
                .list();
    }

    @Override
    public Optional<Instant> latestTakenAt(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("""
                        select taken_at from canvas_snapshots
                        where canvas_id = :canvasId
                        order by taken_at desc
                        limit 1
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) ->
                        resultSet.getObject("taken_at", OffsetDateTime.class).toInstant())
                .optional();
    }

    @Override
    public Optional<CanvasSnapshot> findByVersion(Id canvasId, long version) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(version, "version", 0, Long.MAX_VALUE);
        return jdbc.sql("""
                        select version, state -> 'nodes' as nodes, state -> 'edges' as edges, document
                        from canvas_snapshots
                        where canvas_id = :canvasId and version = :version
                        order by taken_at desc
                        limit 1
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("version", version)
                .query((resultSet, rowNumber) -> mapSnapshot(canvasId, resultSet))
                .optional();
    }

    @Override
    public List<CanvasSnapshotMeta> list(Id canvasId, int limit) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        return jdbc.sql("""
                        select version, taken_at from canvas_snapshots
                        where canvas_id = :canvasId
                        order by taken_at desc
                        limit :limit
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", limit)
                .query((resultSet, rowNumber) -> new CanvasSnapshotMeta(
                        canvasId,
                        resultSet.getLong("version"),
                        resultSet.getObject("taken_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public void prune(Id canvasId, int keep) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(keep, "keep", 1, Integer.MAX_VALUE);
        jdbc.sql("""
                        delete from canvas_snapshots
                        where canvas_id = :canvasId
                          and snapshot_id not in (
                              select snapshot_id from canvas_snapshots
                              where canvas_id = :canvasId
                              order by taken_at desc
                              limit :keep)
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("keep", keep)
                .update();
    }

    private CanvasSnapshot mapSnapshot(Id canvasId, ResultSet resultSet) throws SQLException {
        Canvas canvas = new Canvas(
                canvasId,
                resultSet.getLong("version"),
                codec.nodesFromJson(resultSet.getString("nodes")),
                codec.edgesFromJson(resultSet.getString("edges")));
        String document = resultSet.getString("document");
        return new CanvasSnapshot(canvas, document == null ? null : codec.documentFromJson(document));
    }

    private String stateJson(Canvas canvas) {
        return "{\"nodes\":" + codec.nodesToJson(canvas) + ",\"edges\":" + codec.edgesToJson(canvas) + "}";
    }
}
