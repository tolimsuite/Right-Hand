package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.domain.canvas.NodeMediaVersionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

public final class JdbcNodeMediaVersionRepository implements NodeMediaVersionRepository {

    private static final String COLUMNS =
            "media_version_id, canvas_id, node_id, asset_id, media_type, version, created_by, created_at";

    private final JdbcClient jdbc;

    public JdbcNodeMediaVersionRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(NodeMediaVersion version) {
        Validate.notNull(version, "version");
        jdbc.sql("""
                        insert into canvas_node_media_versions (media_version_id, canvas_id, node_id, asset_id,
                                                               media_type, version, created_by, created_at)
                        values (:mediaVersionId, :canvasId, :nodeId, :assetId, :mediaType, :version, :createdBy,
                                :createdAt)
                        """)
                .param("mediaVersionId", UUID.fromString(version.mediaVersionId().value()))
                .param("canvasId", UUID.fromString(version.canvasId().value()))
                .param("nodeId", UUID.fromString(version.nodeId().value()))
                .param("assetId", UUID.fromString(version.assetId().value()))
                .param("mediaType", version.mediaType())
                .param("version", version.version())
                .param("createdBy", version.createdBy())
                .param("createdAt", version.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public int maxVersion(Id canvasId, Id nodeId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        return jdbc.sql("""
                        select coalesce(max(version), 0) from canvas_node_media_versions
                        where canvas_id = :canvasId and node_id = :nodeId
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .query(Integer.class)
                .single();
    }

    @Override
    public List<NodeMediaVersion> findByNode(Id canvasId, Id nodeId, int limit, int offset) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from canvas_node_media_versions"
                        + " where canvas_id = :canvasId and node_id = :nodeId"
                        + " order by version desc limit :limit offset :offset")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapVersion(resultSet))
                .list();
    }

    @Override
    public long countByNode(Id canvasId, Id nodeId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        return jdbc.sql("""
                        select count(*) from canvas_node_media_versions
                        where canvas_id = :canvasId and node_id = :nodeId
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public int pruneBelow(Id canvasId, Id nodeId, int oldestKeptVersion) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        return jdbc.sql("""
                        delete from canvas_node_media_versions
                        where canvas_id = :canvasId and node_id = :nodeId and version < :oldestKeptVersion
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .param("oldestKeptVersion", oldestKeptVersion)
                .update();
    }

    static NodeMediaVersion mapVersion(ResultSet resultSet) throws SQLException {
        return new NodeMediaVersion(
                Id.of(resultSet.getString("media_version_id")),
                Id.of(resultSet.getString("canvas_id")),
                Id.of(resultSet.getString("node_id")),
                Id.of(resultSet.getString("asset_id")),
                resultSet.getString("media_type"),
                resultSet.getInt("version"),
                resultSet.getString("created_by"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
