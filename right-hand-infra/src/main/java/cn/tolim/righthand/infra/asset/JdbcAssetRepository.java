package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcAssetRepository implements AssetRepository {

    private final JdbcClient jdbc;

    public JdbcAssetRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(MediaAsset asset) {
        Validate.notNull(asset, "asset");
        Id taskId = asset.taskId();
        Id canvasId = asset.canvasId();
        jdbc.sql("""
                        insert into media_assets (asset_id, task_id, canvas_id, uri, mime_type, size_bytes,
                                                  width, height, duration_ms, sha256, created_at)
                        values (:assetId, :taskId, :canvasId, :uri, :mimeType, :sizeBytes,
                                :width, :height, :durationMillis, :sha256, :createdAt)
                        """)
                .param("assetId", UUID.fromString(asset.assetId().value()))
                .param("taskId", taskId == null ? null : UUID.fromString(taskId.value()))
                .param("canvasId", canvasId == null ? null : UUID.fromString(canvasId.value()))
                .param("uri", asset.uri())
                .param("mimeType", asset.mediaType())
                .param("sizeBytes", asset.sizeBytes())
                .param("width", asset.width())
                .param("height", asset.height())
                .param("durationMillis", asset.durationMillis())
                .param("sha256", asset.sha256())
                .param("createdAt", asset.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<MediaAsset> findById(Id assetId) {
        Validate.notNull(assetId, "assetId");
        return jdbc.sql("""
                        select asset_id, task_id, canvas_id, uri, mime_type, size_bytes,
                               width, height, duration_ms, sha256, created_at
                        from media_assets where asset_id = :assetId
                        """)
                .param("assetId", UUID.fromString(assetId.value()))
                .query((resultSet, rowNumber) -> mapAsset(resultSet))
                .optional();
    }

    @Override
    public List<MediaAsset> findByTask(Id taskId) {
        Validate.notNull(taskId, "taskId");
        return jdbc.sql("""
                        select asset_id, task_id, canvas_id, uri, mime_type, size_bytes,
                               width, height, duration_ms, sha256, created_at
                        from media_assets where task_id = :taskId
                        order by created_at desc
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .query((resultSet, rowNumber) -> mapAsset(resultSet))
                .list();
    }

    @Override
    public List<MediaAsset> findByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("""
                        select asset_id, task_id, canvas_id, uri, mime_type, size_bytes,
                               width, height, duration_ms, sha256, created_at
                        from media_assets where canvas_id = :canvasId
                        order by created_at desc
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapAsset(resultSet))
                .list();
    }

    static MediaAsset mapAsset(ResultSet resultSet) throws SQLException {
        return new MediaAsset(
                Id.of(resultSet.getString("asset_id")),
                idOrNull(resultSet.getString("task_id")),
                idOrNull(resultSet.getString("canvas_id")),
                resultSet.getString("uri"),
                resultSet.getString("mime_type"),
                resultSet.getLong("size_bytes"),
                intOrNull(resultSet, "width"),
                intOrNull(resultSet, "height"),
                longOrNull(resultSet, "duration_ms"),
                resultSet.getString("sha256"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static Id idOrNull(String value) {
        return value == null ? null : Id.of(value);
    }

    private static Integer intOrNull(ResultSet resultSet, String column) throws SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }

    private static Long longOrNull(ResultSet resultSet, String column) throws SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }
}
