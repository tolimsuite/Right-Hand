package cn.tolim.righthand.canvas.storyboard;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;
import cn.tolim.righthand.domain.storyboard.StoryboardShotStatus;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoryboardServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id OTHER_CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final Canvases canvases = new Canvases();
    private final InMemoryStoryboardRepository storyboards = new InMemoryStoryboardRepository();
    private final StoryboardService service = new StoryboardService(canvases, storyboards, new ObjectMapper(),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createStoresADraftStoryboardForAnExistingCanvas() {
        canvases.store(CANVAS_ID);

        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);

        assertEquals("Opening", storyboard.title());
        assertEquals(StoryboardStatus.DRAFT, storyboard.status());
        assertEquals(NOW, storyboard.createdAt());
        assertEquals(Optional.of(storyboard), storyboards.findById(CANVAS_ID, storyboard.storyboardId()));
    }

    @Test
    void createRejectsUnknownCanvasesAndUnknownStatuses() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Opening", null)).errorCode());

        canvases.store(CANVAS_ID);
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Opening", "paused")).errorCode());
    }

    @Test
    void listPagesStoryboardsOfTheRequestedCanvasOnly() {
        canvases.store(CANVAS_ID);
        canvases.store(OTHER_CANVAS_ID);
        service.create(CANVAS_ID, "One", null);
        service.create(CANVAS_ID, "Two", null);
        service.create(OTHER_CANVAS_ID, "Other", null);

        PageResponse<Storyboard> firstPage = service.list(CANVAS_ID, PageRequest.of(0, 1));

        assertEquals(2, firstPage.total());
        assertEquals(1, firstPage.items().size());
        assertTrue(firstPage.hasNext());
    }

    @Test
    void scenesAppendInOrdinalOrderAndShotsNestUnderTheirScene() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);

        StoryboardScene first = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene A", "summary",
                Map.of("camera", Map.of("angle", "wide")));
        StoryboardScene second = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene B", null,
                Map.of());
        StoryboardShot shot = service.addShot(CANVAS_ID, storyboard.storyboardId(), second.sceneId(),
                "A lone rider", 4000L, null, "s3://bucket/ref.png", null);

        StoryboardService.StoryboardDetail detail = service.find(CANVAS_ID, storyboard.storyboardId());

        assertEquals(0, first.ordinal());
        assertEquals(1, second.ordinal());
        assertEquals(2, detail.scenes().size());
        assertEquals(first.sceneId(), detail.scenes().get(0).sceneId());
        assertEquals(0, shot.ordinal());
        assertEquals(StoryboardShotStatus.DRAFT, shot.status());
        assertEquals(List.of(shot), detail.shots());
        assertEquals(Map.of("camera", Map.of("angle", "wide")), detail.scenes().get(0).shotJson());
    }

    @Test
    void addSceneRejectsOversizedShotJson() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);
        Map<String, Object> huge = new LinkedHashMap<>();
        huge.put("notes", "x".repeat(SceneJsonDocument.MAX_JSON_LENGTH));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene", null, huge))
                .errorCode());
    }

    @Test
    void sceneOperationsRejectUnknownStoryboardsAndScenes() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);

        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.addScene(CANVAS_ID, Id.generate(), "Scene", null, Map.of())).errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.updateScene(CANVAS_ID, storyboard.storyboardId(), Id.generate(), "Title", null,
                        null)).errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.delete(CANVAS_ID, Id.generate())).errorCode());
    }

    @Test
    void reorderScenesRequiresTheCompleteSceneSetAndRenumbersIt() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);
        StoryboardScene first = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene A", null, Map.of());
        StoryboardScene second = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene B", null, Map.of());

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.reorderScenes(CANVAS_ID, storyboard.storyboardId(), List.of(first.sceneId())))
                .errorCode());

        StoryboardService.StoryboardDetail reordered = service.reorderScenes(CANVAS_ID,
                storyboard.storyboardId(), List.of(second.sceneId(), first.sceneId()));

        assertEquals(List.of(second.sceneId(), first.sceneId()),
                reordered.scenes().stream().map(StoryboardScene::sceneId).toList());
        assertEquals(0, reordered.scenes().get(0).ordinal());
        assertEquals(1, reordered.scenes().get(1).ordinal());
    }

    @Test
    void shotsCanBeUpdatedDeletedAndReorderedWithinTheirScene() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);
        StoryboardScene scene = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene A", null, Map.of());
        StoryboardShot first = service.addShot(CANVAS_ID, storyboard.storyboardId(), scene.sceneId(), "one",
                null, null, null, null);
        StoryboardShot second = service.addShot(CANVAS_ID, storyboard.storyboardId(), scene.sceneId(), "two",
                null, null, null, null);
        Id assetId = Id.generate();

        StoryboardService.SceneDetail updated = service.updateShot(CANVAS_ID, storyboard.storyboardId(),
                scene.sceneId(), first.shotId(), "one revised", 2500L, assetId, "s3://bucket/ref.png",
                "ready");

        StoryboardShot revised = updated.shots().get(0);
        assertEquals("one revised", revised.prompt());
        assertEquals(2500L, revised.durationMs());
        assertEquals(assetId, revised.referenceAssetId());
        assertEquals(StoryboardShotStatus.READY, revised.status());

        StoryboardService.SceneDetail reordered = service.reorderShots(CANVAS_ID, storyboard.storyboardId(),
                scene.sceneId(), List.of(second.shotId(), first.shotId()));
        assertEquals(second.shotId(), reordered.shots().get(0).shotId());
        assertEquals(0, reordered.shots().get(0).ordinal());

        service.deleteShot(CANVAS_ID, storyboard.storyboardId(), scene.sceneId(), second.shotId());
        assertEquals(List.of(first.shotId()), storyboards.findShots(scene.sceneId()).stream()
                .map(StoryboardShot::shotId).toList());
    }

    @Test
    void deleteRemovesTheStoryboardWithItsScenes() {
        canvases.store(CANVAS_ID);
        Storyboard storyboard = service.create(CANVAS_ID, "Opening", null);
        StoryboardScene scene = service.addScene(CANVAS_ID, storyboard.storyboardId(), "Scene A", null, Map.of());

        service.delete(CANVAS_ID, storyboard.storyboardId());

        assertTrue(storyboards.findScenes(storyboard.storyboardId()).isEmpty());
        assertTrue(storyboards.findShots(scene.sceneId()).isEmpty());
        assertTrue(storyboards.findById(CANVAS_ID, storyboard.storyboardId()).isEmpty());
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
}
