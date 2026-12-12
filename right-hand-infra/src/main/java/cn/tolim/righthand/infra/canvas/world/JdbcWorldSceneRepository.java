package cn.tolim.righthand.infra.canvas.world;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.domain.world.WorldSceneRepository;
import cn.tolim.righthand.infra.canvas.storyboard.SceneJsonCodec;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcWorldSceneRepository implements WorldSceneRepository {

    private static final String COLUMNS =
            "world_scene_id, canvas_id, name, scene_json, storyboard_scene_id, created_at, updated_at";

    private final JdbcClient jdbc;
    private final SceneJsonCodec codec;

    public JdbcWorldSceneRepository(JdbcClient jdbc, SceneJsonCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public void save(WorldScene scene) {
        Validate.notNull(scene, "scene");
        jdbc.sql("""
                        insert into world_scenes (world_scene_id, canvas_id, name, scene_json, storyboard_scene_id,
                                                  created_at, updated_at)
                        values (:worldSceneId, :canvasId, :name, cast(:sceneJson as jsonb), :storyboardSceneId,
                                :createdAt, :updatedAt)
                        """)
                .param("worldSceneId", UUID.fromString(scene.worldSceneId().value()))
                .param("canvasId", UUID.fromString(scene.canvasId().value()))
                .param("name", scene.name())
                .param("sceneJson", codec.toJson(scene.sceneJson()))
                .param("storyboardSceneId", nullableUuid(scene.storyboardSceneId()))
                .param("createdAt", scene.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", scene.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void update(WorldScene scene) {
        Validate.notNull(scene, "scene");
        jdbc.sql("""
                        update world_scenes set name = :name, scene_json = cast(:sceneJson as jsonb),
                                                storyboard_scene_id = :storyboardSceneId,
                                                updated_at = :updatedAt
                        where canvas_id = :canvasId and world_scene_id = :worldSceneId
                        """)
                .param("canvasId", UUID.fromString(scene.canvasId().value()))
                .param("worldSceneId", UUID.fromString(scene.worldSceneId().value()))
                .param("name", scene.name())
                .param("sceneJson", codec.toJson(scene.sceneJson()))
                .param("storyboardSceneId", nullableUuid(scene.storyboardSceneId()))
                .param("updatedAt", scene.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<WorldScene> findById(Id canvasId, Id worldSceneId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(worldSceneId, "worldSceneId");
        return jdbc.sql("select " + COLUMNS + " from world_scenes"
                        + " where canvas_id = :canvasId and world_scene_id = :worldSceneId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("worldSceneId", UUID.fromString(worldSceneId.value()))
                .query((resultSet, rowNumber) -> mapScene(resultSet))
                .optional();
    }

    @Override
    public List<WorldScene> findByCanvas(Id canvasId, int limit, int offset) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from world_scenes where canvas_id = :canvasId"
                        + " order by created_at desc, world_scene_id desc limit :limit offset :offset")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapScene(resultSet))
                .list();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select count(*) from world_scenes where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public boolean delete(Id canvasId, Id worldSceneId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(worldSceneId, "worldSceneId");
        return jdbc.sql("delete from world_scenes where canvas_id = :canvasId and world_scene_id = :worldSceneId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("worldSceneId", UUID.fromString(worldSceneId.value()))
                .update() > 0;
    }

    private WorldScene mapScene(ResultSet resultSet) throws SQLException {
        return new WorldScene(
                Id.of(resultSet.getString("world_scene_id")),
                Id.of(resultSet.getString("canvas_id")),
                resultSet.getString("name"),
                codec.fromJson(resultSet.getString("scene_json")),
                nullableId(resultSet, "storyboard_scene_id"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private static UUID nullableUuid(Id id) {
        return id == null ? null : UUID.fromString(id.value());
    }

    private static Id nullableId(ResultSet resultSet, String column) throws SQLException {
        UUID value = resultSet.getObject(column, UUID.class);
        return value == null ? null : Id.of(value.toString());
    }
}
