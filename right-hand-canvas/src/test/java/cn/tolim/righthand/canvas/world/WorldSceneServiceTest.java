package cn.tolim.righthand.canvas.world;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.storyboard.InMemoryStoryboardRepository;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.domain.world.WorldSceneRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorldSceneServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id OTHER_CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final Canvases canvases = new Canvases();
    private final InMemoryStoryboardRepository storyboards = new InMemoryStoryboardRepository();
    private final InMemoryWorldScenes worldScenes = new InMemoryWorldScenes();
    private final WorldSceneService service = new WorldSceneService(canvases, storyboards, worldScenes,
            new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createStoresTheSceneDocumentForAnExistingCanvas() {
        canvases.store(CANVAS_ID);
        Map<String, Object> document = defaultDocument();

        WorldScene scene = service.create(CANVAS_ID, "Rooftop", document, null);

        assertEquals("Rooftop", scene.name());
        assertEquals(document, scene.sceneJson());
        assertEquals(NOW, scene.createdAt());
        assertEquals(Optional.of(scene), worldScenes.findById(CANVAS_ID, scene.worldSceneId()));
    }

    @Test
    void createRejectsUnknownCanvasesAndMalformedSceneDocuments() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", defaultDocument(), null)).errorCode());

        canvases.store(CANVAS_ID);
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", Map.of("environment", "sunset"), null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", Map.of("characters", List.of("hero")), null))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", Map.of("notes", "x".repeat(70_000)), null))
                .errorCode());
    }

    @Test
    void storyboardSceneAssociationMustBelongToTheSameCanvas() {
        canvases.store(CANVAS_ID);
        canvases.store(OTHER_CANVAS_ID);
        Storyboard storyboard = new Storyboard(Id.generate(), OTHER_CANVAS_ID, "Other",
                StoryboardStatus.DRAFT, NOW, NOW);
        storyboards.save(storyboard);
        Id foreignSceneId = Id.generate();
        storyboards.saveScene(new StoryboardScene(foreignSceneId, storyboard.storyboardId(), 0,
                "Scene", null, Map.of(), NOW, NOW));

        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", defaultDocument(), Id.generate())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Rooftop", defaultDocument(), foreignSceneId)).errorCode());
    }

    @Test
    void listPagesScenesOfTheRequestedCanvas() {
        canvases.store(CANVAS_ID);
        service.create(CANVAS_ID, "One", defaultDocument(), null);
        service.create(CANVAS_ID, "Two", defaultDocument(), null);

        PageResponse<WorldScene> page = service.list(CANVAS_ID, PageRequest.of(0, 1));

        assertEquals(2, page.total());
        assertEquals(1, page.items().size());
        assertEquals(true, page.hasNext());
    }

    @Test
    void replaceRewritesTheDocumentAndClearsTheAssociationWhenOmitted() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = new Storyboard(Id.generate(), CANVAS_ID, "Board",
                StoryboardStatus.DRAFT, NOW, NOW);
        storyboards.save(storyboard);
        Id sceneId = Id.generate();
        storyboards.saveScene(new StoryboardScene(sceneId, storyboard.storyboardId(), 0, "Scene", null,
                Map.of(), NOW, NOW));
        WorldScene created = service.create(CANVAS_ID, "Rooftop", defaultDocument(), sceneId);

        WorldScene replaced = service.replace(CANVAS_ID, created.worldSceneId(), "Rooftop night",
                Map.of("camera", Map.of("move", "dolly")), null);

        assertEquals("Rooftop night", replaced.name());
        assertEquals(Map.of("camera", Map.of("move", "dolly")), replaced.sceneJson());
        assertNull(replaced.storyboardSceneId());
    }

    @Test
    void findAndDeleteRejectUnknownScenesAndCanvases() {
        canvases.store(CANVAS_ID);
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.find(CANVAS_ID, Id.generate())).errorCode());
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.list(OTHER_CANVAS_ID, PageRequest.of(0, 10))).errorCode());

        WorldScene scene = service.create(CANVAS_ID, "Rooftop", defaultDocument(), null);
        service.delete(CANVAS_ID, scene.worldSceneId());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.delete(CANVAS_ID, scene.worldSceneId())).errorCode());
    }

    private static Map<String, Object> defaultDocument() {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("environment", Map.of("timeOfDay", "night"));
        document.put("characters", List.of(Map.of("name", "hero")));
        document.put("camera", Map.of("angle", "wide"));
        return document;
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Id canvasId) {
            stored.put(canvasId, new Canvas(canvasId, 0, List.of(), List.of()));
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(stored.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(stored.values());
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            stored.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            stored.remove(canvasId);
        }
    }

    private static final class InMemoryWorldScenes implements WorldSceneRepository {

        private final Map<Id, WorldScene> stored = new LinkedHashMap<>();

        @Override
        public void save(WorldScene scene) {
            stored.put(scene.worldSceneId(), scene);
        }

        @Override
        public void update(WorldScene scene) {
            stored.put(scene.worldSceneId(), scene);
        }

        @Override
        public Optional<WorldScene> findById(Id canvasId, Id worldSceneId) {
            return Optional.ofNullable(stored.get(worldSceneId))
                    .filter(scene -> scene.canvasId().equals(canvasId));
        }

        @Override
        public List<WorldScene> findByCanvas(Id canvasId, int limit, int offset) {
            return stored.values().stream()
                    .filter(scene -> scene.canvasId().equals(canvasId))
                    .sorted(Comparator.comparing(WorldScene::createdAt).reversed())
                    .skip(offset)
                    .limit(limit)
                    .toList();
        }

        @Override
        public long countByCanvas(Id canvasId) {
            return stored.values().stream().filter(scene -> scene.canvasId().equals(canvasId)).count();
        }

        @Override
        public boolean delete(Id canvasId, Id worldSceneId) {
            return findById(canvasId, worldSceneId).map(found -> {
                stored.remove(worldSceneId);
                return true;
            }).orElse(false);
        }
    }
}
