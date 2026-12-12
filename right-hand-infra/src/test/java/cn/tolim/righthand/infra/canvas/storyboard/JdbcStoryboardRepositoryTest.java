package cn.tolim.righthand.infra.canvas.storyboard;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;
import cn.tolim.righthand.domain.storyboard.StoryboardShotStatus;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcStoryboardRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcStoryboardRepository repository;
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
        repository = new JdbcStoryboardRepository(jdbc, new SceneJsonCodec(new ObjectMapper()));
    }

    @BeforeEach
    void reseedCanvas() {
        jdbc.sql("delete from storyboards").update();
        jdbc.sql("delete from canvases").update();
        canvasId = seedCanvas();
    }

    @Test
    void storyboardsRoundTripScopedToTheirCanvas() {
        Id otherCanvasId = seedCanvas();
        Storyboard older = storyboard("Older", NOW);
        Storyboard newer = storyboard("Newer", NOW.plusSeconds(60));
        repository.save(older);
        repository.save(newer);

        assertEquals(Optional.of(older), repository.findById(canvasId, older.storyboardId()));
        assertTrue(repository.findById(otherCanvasId, older.storyboardId()).isEmpty());
        assertEquals(2, repository.countByCanvas(canvasId));
        assertEquals(List.of(newer.storyboardId(), older.storyboardId()),
                repository.findByCanvas(canvasId, 10, 0).stream().map(Storyboard::storyboardId).toList());
        assertEquals(1, repository.findByCanvas(canvasId, 1, 1).size());
    }

    @Test
    void updatesRewriteTitleStatusAndTimestamps() {
        Storyboard storyboard = storyboard("Older", NOW);
        repository.save(storyboard);
        Storyboard renamed = storyboard.renamed("Renamed", StoryboardStatus.ACTIVE, NOW.plusSeconds(120));

        repository.update(renamed);

        assertEquals(Optional.of(renamed), repository.findById(canvasId, storyboard.storyboardId()));
    }

    @Test
    void scenesAndShotsRoundTripWithOrdinalsAndShotJson() {
        Storyboard storyboard = storyboard("Board", NOW);
        repository.save(storyboard);
        StoryboardScene first = scene(storyboard.storyboardId(), 0, "First", Map.of("camera", Map.of("angle",
                "wide")));
        StoryboardScene second = scene(storyboard.storyboardId(), 1, "Second", Map.of());
        repository.saveScene(first);
        repository.saveScene(second);
        StoryboardShot firstShot = shot(first.sceneId(), 0, "opening", "s3://bucket/ref.png");
        StoryboardShot secondShot = shot(first.sceneId(), 1, "closing", null);
        repository.saveShot(firstShot);
        repository.saveShot(secondShot);

        assertEquals(Map.of("camera", Map.of("angle", "wide")),
                repository.findSceneById(storyboard.storyboardId(), first.sceneId()).orElseThrow().shotJson());
        assertEquals(List.of(first.sceneId(), second.sceneId()),
                repository.findScenes(storyboard.storyboardId()).stream().map(StoryboardScene::sceneId).toList());
        assertEquals(1, repository.maxSceneOrdinal(storyboard.storyboardId()));
        assertEquals(2, repository.countScenes(storyboard.storyboardId()));
        assertEquals(List.of(firstShot.shotId(), secondShot.shotId()),
                repository.findShotsByStoryboard(storyboard.storyboardId()).stream()
                        .map(StoryboardShot::shotId).toList());
        assertEquals(1, repository.maxShotOrdinal(first.sceneId()));
        assertEquals(2, repository.countShots(first.sceneId()));
    }

    @Test
    void sceneCanvasIdsResolveThroughTheirStoryboard() {
        Storyboard storyboard = storyboard("Board", NOW);
        repository.save(storyboard);
        StoryboardScene scene = scene(storyboard.storyboardId(), 0, "First", Map.of());
        repository.saveScene(scene);

        assertEquals(Optional.of(canvasId), repository.findSceneCanvasId(scene.sceneId()));
        assertTrue(repository.findSceneCanvasId(Id.generate()).isEmpty());
    }

    @Test
    void sceneAndShotOrdinalsCanBeRewrittenIndependently() {
        Storyboard storyboard = storyboard("Board", NOW);
        repository.save(storyboard);
        StoryboardScene scene = scene(storyboard.storyboardId(), 0, "First", Map.of());
        repository.saveScene(scene);
        StoryboardShot shot = shot(scene.sceneId(), 0, "opening", null);
        repository.saveShot(shot);

        repository.updateSceneOrdinal(scene.sceneId(), 7);
        repository.updateShotOrdinal(shot.shotId(), 3);

        assertEquals(7, repository.findSceneById(storyboard.storyboardId(), scene.sceneId()).orElseThrow()
                .ordinal());
        assertEquals(3, repository.findShots(scene.sceneId()).getFirst().ordinal());
    }

    @Test
    void sceneUpdatesRewriteTheShotJson() {
        Storyboard storyboard = storyboard("Board", NOW);
        repository.save(storyboard);
        StoryboardScene scene = scene(storyboard.storyboardId(), 0, "First", Map.of());
        repository.saveScene(scene);

        repository.updateScene(scene.revised("Revised", "summary", Map.of("camera", Map.of("move", "pan")),
                NOW.plusSeconds(30)));

        StoryboardScene stored = repository.findSceneById(storyboard.storyboardId(), scene.sceneId())
                .orElseThrow();
        assertEquals("Revised", stored.title());
        assertEquals(Map.of("camera", Map.of("move", "pan")), stored.shotJson());
    }

    @Test
    void deletingAStoryboardCascadesItsScenesAndShots() {
        Storyboard storyboard = storyboard("Board", NOW);
        repository.save(storyboard);
        StoryboardScene scene = scene(storyboard.storyboardId(), 0, "First", Map.of());
        repository.saveScene(scene);
        repository.saveShot(shot(scene.sceneId(), 0, "opening", null));

        assertFalse(repository.delete(canvasId, Id.generate()));
        assertTrue(repository.delete(canvasId, storyboard.storyboardId()));

        assertTrue(repository.findScenes(storyboard.storyboardId()).isEmpty());
        assertEquals(0, repository.countShots(scene.sceneId()));
    }

    private static Id seedCanvas() {
        Id seeded = Id.generate();
        jdbc.sql("insert into canvases (canvas_id, version, created_at, updated_at)"
                        + " values (:canvasId, 0, now(), now())")
                .param("canvasId", UUID.fromString(seeded.value()))
                .update();
        return seeded;
    }

    private static Storyboard storyboard(String title, Instant at) {
        return new Storyboard(Id.generate(), canvasId, title, StoryboardStatus.DRAFT, at, at);
    }

    private static StoryboardScene scene(Id storyboardId, int ordinal, String title,
                                         Map<String, Object> shotJson) {
        return new StoryboardScene(Id.generate(), storyboardId, ordinal, title, null, shotJson, NOW, NOW);
    }

    private static StoryboardShot shot(Id sceneId, int ordinal, String prompt, String referenceUri) {
        return new StoryboardShot(Id.generate(), sceneId, ordinal, prompt, 1000L, null, referenceUri,
                StoryboardShotStatus.DRAFT, NOW, NOW);
    }
}
