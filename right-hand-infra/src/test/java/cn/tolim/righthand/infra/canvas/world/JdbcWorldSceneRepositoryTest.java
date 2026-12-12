package cn.tolim.righthand.infra.canvas.world;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.infra.canvas.storyboard.SceneJsonCodec;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcWorldSceneRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcWorldSceneRepository repository;
    private static Id canvasId;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        repository = new JdbcWorldSceneRepository(jdbc, new SceneJsonCodec(new ObjectMapper()));
    }

    @BeforeEach
    void reseedCanvas() {
        jdbc.sql("delete from world_scenes").update();
        jdbc.sql("delete from storyboards").update();
        jdbc.sql("delete from canvases").update();
        canvasId = seedCanvas();
    }

    @Test
    void scenesRoundTripScopedToTheirCanvasWithTheirDocument() {
        Id otherCanvasId = seedCanvas();
        Map<String, Object> document = Map.of("environment", Map.of("timeOfDay", "night"),
                "characters", List.of(Map.of("name", "hero")), "camera", Map.of("angle", "wide"));
        WorldScene older = scene("Rooftop", document, NOW);
        WorldScene newer = scene("Street", Map.of(), NOW.plusSeconds(60));
        repository.save(older);
        repository.save(newer);

        WorldScene stored = repository.findById(canvasId, older.worldSceneId()).orElseThrow();
        assertEquals(document, stored.sceneJson());
        assertNull(stored.storyboardSceneId());
        assertTrue(repository.findById(otherCanvasId, older.worldSceneId()).isEmpty());
        assertEquals(2, repository.countByCanvas(canvasId));
        assertEquals(List.of(newer.worldSceneId(), older.worldSceneId()),
                repository.findByCanvas(canvasId, 10, 0).stream().map(WorldScene::worldSceneId).toList());
    }

    @Test
    void updatesRewriteTheDocumentAndTheStoryboardAssociation() {
        WorldScene scene = scene("Rooftop", Map.of(), NOW);
        repository.save(scene);
        Id storyboardSceneId = seedStoryboardScene();

        repository.update(scene.revised("Rooftop night", Map.of("camera", Map.of("move", "dolly")),
                storyboardSceneId, NOW.plusSeconds(60)));

        WorldScene stored = repository.findById(canvasId, scene.worldSceneId()).orElseThrow();
        assertEquals("Rooftop night", stored.name());
        assertEquals(storyboardSceneId, stored.storyboardSceneId());
        assertEquals(Map.of("camera", Map.of("move", "dolly")), stored.sceneJson());
    }

    @Test
    void deletingTheLinkedStoryboardSceneClearsTheAssociation() {
        WorldScene scene = scene("Rooftop", Map.of(), NOW);
        repository.save(scene);
        Id storyboardSceneId = seedStoryboardScene();
        repository.update(scene.revised("Rooftop", Map.of(), storyboardSceneId, NOW.plusSeconds(60)));

        jdbc.sql("delete from storyboard_scenes where scene_id = :sceneId")
                .param("sceneId", UUID.fromString(storyboardSceneId.value()))
                .update();

        assertNull(repository.findById(canvasId, scene.worldSceneId()).orElseThrow().storyboardSceneId());
    }

    @Test
    void deleteIsScopedToTheCanvas() {
        Id otherCanvasId = seedCanvas();
        WorldScene scene = scene("Rooftop", Map.of(), NOW);
        repository.save(scene);

        assertTrue(!repository.delete(otherCanvasId, scene.worldSceneId()));
        assertTrue(repository.delete(canvasId, scene.worldSceneId()));
        assertTrue(repository.findById(canvasId, scene.worldSceneId()).isEmpty());
    }

    private static Id seedCanvas() {
        Id seeded = Id.generate();
        jdbc.sql("insert into canvases (canvas_id, version, created_at, updated_at)"
                        + " values (:canvasId, 0, now(), now())")
                .param("canvasId", UUID.fromString(seeded.value()))
                .update();
        return seeded;
    }

    private static Id seedStoryboardScene() {
        Id storyboardId = Id.generate();
        Id sceneId = Id.generate();
        jdbc.sql("insert into storyboards (storyboard_id, canvas_id, title, status, created_at, updated_at)"
                        + " values (:storyboardId, :canvasId, 'Board', 'draft', now(), now())")
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .param("canvasId", UUID.fromString(canvasId.value()))
                .update();
        jdbc.sql("""
                        insert into storyboard_scenes (scene_id, storyboard_id, ordinal, title, shot_json,
                                                       created_at, updated_at)
                        values (:sceneId, :storyboardId, 0, 'Scene', '{}'::jsonb, now(), now())
                        """)
                .param("sceneId", UUID.fromString(sceneId.value()))
                .param("storyboardId", UUID.fromString(storyboardId.value()))
                .update();
        return sceneId;
    }

    private static WorldScene scene(String name, Map<String, Object> document, Instant at) {
        return new WorldScene(Id.generate(), canvasId, name, document, null, at, at);
    }
}
