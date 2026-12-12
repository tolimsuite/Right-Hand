package cn.tolim.righthand.infra.canvas.storyboard;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardRepository;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;
import cn.tolim.righthand.domain.storyboard.StoryboardShotStatus;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcStoryboardRepository implements StoryboardRepository {

    private static final String COLUMNS = "storyboard_id, canvas_id, title, status, created_at, updated_at";
    private static final String SCENE_COLUMNS =
            "scene_id, storyboard_id, ordinal, title, summary, shot_json, created_at, updated_at";
    private static final String SHOT_COLUMNS = "shot_id, scene_id, ordinal, prompt, duration_ms,"
            + " reference_asset_id, reference_uri, status, created_at, updated_at";

    private final JdbcClient jdbc;
    private final SceneJsonCodec codec;

    public JdbcStoryboardRepository(JdbcClient jdbc, SceneJsonCodec codec) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.codec = Validate.notNull(codec, "codec");
    }

    @Override
    public void save(Storyboard storyboard) {
        Validate.notNull(storyboard, "storyboard");
        jdbc.sql("""
                        insert into storyboards (storyboard_id, canvas_id, title, status, created_at, updated_at)
                        values (:storyboardId, :canvasId, :title, :status, :createdAt, :updatedAt)
                        """)
                .param("storyboardId", UUID.fromString(storyboard.storyboardId().value()))
                .param("canvasId", UUID.fromString(storyboard.canvasId().value()))
                .param("title", storyboard.title())
                .param("status", storyboard.status().wireValue())
                .param("createdAt", storyboard.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", storyboard.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void update(Storyboard storyboard) {
        Validate.notNull(storyboard, "storyboard");
        jdbc.sql("""
                        update storyboards set title = :title, status = :status, updated_at = :updatedAt
                        where canvas_id = :canvasId and storyboard_id = :storyboardId
                        """)
                .param("canvasId", UUID.fromString(storyboard.canvasId().value()))
                .param("storyboardId", UUID.fromString(storyboard.storyboardId().value()))
                .param("title", storyboard.title())
                .param("status", storyboard.status().wireValue())
                .param("updatedAt", storyboard.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<Storyboard> findById(Id canvasId, Id storyboardId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("select " + COLUMNS + " from storyboards"
                        + " where canvas_id = :canvasId and storyboard_id = :storyboardId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .query((resultSet, rowNumber) -> mapStoryboard(resultSet))
                .optional();
    }

    @Override
    public List<Storyboard> findByCanvas(Id canvasId, int limit, int offset) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from storyboards where canvas_id = :canvasId"
                        + " order by created_at desc, storyboard_id desc limit :limit offset :offset")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapStoryboard(resultSet))
                .list();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select count(*) from storyboards where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public boolean delete(Id canvasId, Id storyboardId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("delete from storyboards where canvas_id = :canvasId and storyboard_id = :storyboardId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .update() > 0;
    }

    @Override
    public void saveScene(StoryboardScene scene) {
        Validate.notNull(scene, "scene");
        jdbc.sql("""
                        insert into storyboard_scenes (scene_id, storyboard_id, ordinal, title, summary, shot_json,
                                                      created_at, updated_at)
                        values (:sceneId, :storyboardId, :ordinal, :title, :summary, cast(:shotJson as jsonb),
                                :createdAt, :updatedAt)
                        """)
                .param("sceneId", UUID.fromString(scene.sceneId().value()))
                .param("storyboardId", UUID.fromString(scene.storyboardId().value()))
                .param("ordinal", scene.ordinal())
                .param("title", scene.title())
                .param("summary", scene.summary())
                .param("shotJson", codec.toJson(scene.shotJson()))
                .param("createdAt", scene.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", scene.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void updateScene(StoryboardScene scene) {
        Validate.notNull(scene, "scene");
        jdbc.sql("""
                        update storyboard_scenes set title = :title, summary = :summary,
                                                     shot_json = cast(:shotJson as jsonb), updated_at = :updatedAt
                        where scene_id = :sceneId
                        """)
                .param("sceneId", UUID.fromString(scene.sceneId().value()))
                .param("title", scene.title())
                .param("summary", scene.summary())
                .param("shotJson", codec.toJson(scene.shotJson()))
                .param("updatedAt", scene.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<StoryboardScene> findSceneById(Id storyboardId, Id sceneId) {
        Validate.notNull(storyboardId, "storyboardId");
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("select " + SCENE_COLUMNS + " from storyboard_scenes"
                        + " where storyboard_id = :storyboardId and scene_id = :sceneId")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .param("sceneId", UUID.fromString(sceneId.value()))
                .query((resultSet, rowNumber) -> mapScene(resultSet))
                .optional();
    }

    @Override
    public List<StoryboardScene> findScenes(Id storyboardId) {
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("select " + SCENE_COLUMNS + " from storyboard_scenes"
                        + " where storyboard_id = :storyboardId order by ordinal asc, scene_id asc")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .query((resultSet, rowNumber) -> mapScene(resultSet))
                .list();
    }

    @Override
    public long countScenes(Id storyboardId) {
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("select count(*) from storyboard_scenes where storyboard_id = :storyboardId")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public int maxSceneOrdinal(Id storyboardId) {
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("select coalesce(max(ordinal), -1) from storyboard_scenes"
                        + " where storyboard_id = :storyboardId")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .query(Integer.class)
                .single();
    }

    @Override
    public boolean deleteScene(Id storyboardId, Id sceneId) {
        Validate.notNull(storyboardId, "storyboardId");
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("delete from storyboard_scenes"
                        + " where storyboard_id = :storyboardId and scene_id = :sceneId")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .param("sceneId", UUID.fromString(sceneId.value()))
                .update() > 0;
    }

    @Override
    public void updateSceneOrdinal(Id sceneId, int ordinal) {
        Validate.notNull(sceneId, "sceneId");
        Validate.range(ordinal, "ordinal", 0, Integer.MAX_VALUE);
        jdbc.sql("update storyboard_scenes set ordinal = :ordinal where scene_id = :sceneId")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .param("ordinal", ordinal)
                .update();
    }

    @Override
    public Optional<Id> findSceneCanvasId(Id sceneId) {
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("""
                        select storyboards.canvas_id from storyboard_scenes
                        join storyboards on storyboards.storyboard_id = storyboard_scenes.storyboard_id
                        where storyboard_scenes.scene_id = :sceneId
                        """)
                .param("sceneId", UUID.fromString(sceneId.value()))
                .query(String.class)
                .optional()
                .map(Id::of);
    }

    @Override
    public void saveShot(StoryboardShot shot) {
        Validate.notNull(shot, "shot");
        jdbc.sql("""
                        insert into storyboard_shots (shot_id, scene_id, ordinal, prompt, duration_ms,
                                                      reference_asset_id, reference_uri, status, created_at,
                                                      updated_at)
                        values (:shotId, :sceneId, :ordinal, :prompt, :durationMs, :referenceAssetId,
                                :referenceUri, :status, :createdAt, :updatedAt)
                        """)
                .param("shotId", UUID.fromString(shot.shotId().value()))
                .param("sceneId", UUID.fromString(shot.sceneId().value()))
                .param("ordinal", shot.ordinal())
                .param("prompt", shot.prompt())
                .param("durationMs", shot.durationMs())
                .param("referenceAssetId", nullableUuid(shot.referenceAssetId()))
                .param("referenceUri", shot.referenceUri())
                .param("status", shot.status().wireValue())
                .param("createdAt", shot.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", shot.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void updateShot(StoryboardShot shot) {
        Validate.notNull(shot, "shot");
        jdbc.sql("""
                        update storyboard_shots set prompt = :prompt, duration_ms = :durationMs,
                                                    reference_asset_id = :referenceAssetId,
                                                    reference_uri = :referenceUri, status = :status,
                                                    updated_at = :updatedAt
                        where shot_id = :shotId
                        """)
                .param("shotId", UUID.fromString(shot.shotId().value()))
                .param("prompt", shot.prompt())
                .param("durationMs", shot.durationMs())
                .param("referenceAssetId", nullableUuid(shot.referenceAssetId()))
                .param("referenceUri", shot.referenceUri())
                .param("status", shot.status().wireValue())
                .param("updatedAt", shot.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<StoryboardShot> findShotById(Id sceneId, Id shotId) {
        Validate.notNull(sceneId, "sceneId");
        Validate.notNull(shotId, "shotId");
        return jdbc.sql("select " + SHOT_COLUMNS + " from storyboard_shots"
                        + " where scene_id = :sceneId and shot_id = :shotId")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .param("shotId", UUID.fromString(shotId.value()))
                .query((resultSet, rowNumber) -> mapShot(resultSet))
                .optional();
    }

    @Override
    public List<StoryboardShot> findShots(Id sceneId) {
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("select " + SHOT_COLUMNS + " from storyboard_shots"
                        + " where scene_id = :sceneId order by ordinal asc, shot_id asc")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .query((resultSet, rowNumber) -> mapShot(resultSet))
                .list();
    }

    @Override
    public List<StoryboardShot> findShotsByStoryboard(Id storyboardId) {
        Validate.notNull(storyboardId, "storyboardId");
        return jdbc.sql("""
                        select shots.shot_id, shots.scene_id, shots.ordinal, shots.prompt, shots.duration_ms,
                               shots.reference_asset_id, shots.reference_uri, shots.status, shots.created_at,
                               shots.updated_at
                        from storyboard_shots shots
                        join storyboard_scenes scenes on scenes.scene_id = shots.scene_id
                        where scenes.storyboard_id = :storyboardId
                        order by scenes.ordinal asc, shots.ordinal asc, shots.shot_id asc
                        """)
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .query((resultSet, rowNumber) -> mapShot(resultSet))
                .list();
    }

    @Override
    public long countShots(Id sceneId) {
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("select count(*) from storyboard_shots where scene_id = :sceneId")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public int maxShotOrdinal(Id sceneId) {
        Validate.notNull(sceneId, "sceneId");
        return jdbc.sql("select coalesce(max(ordinal), -1) from storyboard_shots where scene_id = :sceneId")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .query(Integer.class)
                .single();
    }

    @Override
    public boolean deleteShot(Id sceneId, Id shotId) {
        Validate.notNull(sceneId, "sceneId");
        Validate.notNull(shotId, "shotId");
        return jdbc.sql("delete from storyboard_shots where scene_id = :sceneId and shot_id = :shotId")
                .param("sceneId", UUID.fromString(sceneId.value()))
                .param("shotId", UUID.fromString(shotId.value()))
                .update() > 0;
    }

    @Override
    public void updateShotOrdinal(Id shotId, int ordinal) {
        Validate.notNull(shotId, "shotId");
        Validate.range(ordinal, "ordinal", 0, Integer.MAX_VALUE);
        jdbc.sql("update storyboard_shots set ordinal = :ordinal where shot_id = :shotId")
                .param("shotId", UUID.fromString(shotId.value()))
                .param("ordinal", ordinal)
                .update();
    }

    static Storyboard mapStoryboard(ResultSet resultSet) throws SQLException {
        return new Storyboard(
                Id.of(resultSet.getString("storyboard_id")),
                Id.of(resultSet.getString("canvas_id")),
                resultSet.getString("title"),
                StoryboardStatus.fromWire(resultSet.getString("status")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private StoryboardScene mapScene(ResultSet resultSet) throws SQLException {
        return new StoryboardScene(
                Id.of(resultSet.getString("scene_id")),
                Id.of(resultSet.getString("storyboard_id")),
                resultSet.getInt("ordinal"),
                resultSet.getString("title"),
                resultSet.getString("summary"),
                codec.fromJson(resultSet.getString("shot_json")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    static StoryboardShot mapShot(ResultSet resultSet) throws SQLException {
        return new StoryboardShot(
                Id.of(resultSet.getString("shot_id")),
                Id.of(resultSet.getString("scene_id")),
                resultSet.getInt("ordinal"),
                resultSet.getString("prompt"),
                resultSet.getLong("duration_ms"),
                nullableId(resultSet, "reference_asset_id"),
                resultSet.getString("reference_uri"),
                StoryboardShotStatus.fromWire(resultSet.getString("status")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    static UUID nullableUuid(Id id) {
        return id == null ? null : UUID.fromString(id.value());
    }

    static Id nullableId(ResultSet resultSet, String column) throws SQLException {
        UUID value = resultSet.getObject(column, UUID.class);
        return value == null ? null : Id.of(value.toString());
    }
}
