package cn.tolim.righthand.canvas.world;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.storyboard.SceneJsonDocument;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.storyboard.StoryboardRepository;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.domain.world.WorldSceneRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class WorldSceneService {

    private static final String ENVIRONMENT_KEY = "environment";
    private static final String CHARACTERS_KEY = "characters";
    private static final String CAMERA_KEY = "camera";

    private final CanvasRepository canvasRepository;
    private final StoryboardRepository storyboardRepository;
    private final WorldSceneRepository sceneRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public WorldSceneService(CanvasRepository canvasRepository, StoryboardRepository storyboardRepository,
                             WorldSceneRepository sceneRepository, ObjectMapper objectMapper, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.storyboardRepository = Validate.notNull(storyboardRepository, "storyboardRepository");
        this.sceneRepository = Validate.notNull(sceneRepository, "sceneRepository");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.clock = Validate.notNull(clock, "clock");
    }

    public WorldScene create(Id canvasId, String name, Map<String, Object> sceneJson, Id storyboardSceneId) {
        requireCanvas(canvasId);
        requireValidScene(canvasId, sceneJson, storyboardSceneId);
        Instant now = clock.instant();
        WorldScene scene = new WorldScene(Id.generate(), canvasId, name, sceneJson, storyboardSceneId, now, now);
        sceneRepository.save(scene);
        return scene;
    }

    public PageResponse<WorldScene> list(Id canvasId, PageRequest page) {
        Validate.notNull(page, "page");
        requireCanvas(canvasId);
        return PageResponse.of(sceneRepository.findByCanvas(canvasId, page.size(), (int) page.offset()),
                sceneRepository.countByCanvas(canvasId), page);
    }

    public WorldScene find(Id canvasId, Id worldSceneId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(worldSceneId, "worldSceneId");
        return sceneRepository.findById(canvasId, worldSceneId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, worldSceneId.value()));
    }

    public WorldScene replace(Id canvasId, Id worldSceneId, String name, Map<String, Object> sceneJson,
                              Id storyboardSceneId) {
        WorldScene current = find(canvasId, worldSceneId);
        requireValidScene(canvasId, sceneJson, storyboardSceneId);
        WorldScene updated = current.revised(name, sceneJson, storyboardSceneId, clock.instant());
        sceneRepository.update(updated);
        return updated;
    }

    public void delete(Id canvasId, Id worldSceneId) {
        find(canvasId, worldSceneId);
        if (!sceneRepository.delete(canvasId, worldSceneId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, worldSceneId.value());
        }
    }

    private void requireValidScene(Id canvasId, Map<String, Object> sceneJson, Id storyboardSceneId) {
        SceneJsonDocument.requireWithinSize(sceneJson, objectMapper, "sceneJson");
        requireObjectUnlessAbsent(sceneJson, ENVIRONMENT_KEY);
        requireObjectUnlessAbsent(sceneJson, CAMERA_KEY);
        requireObjectListUnlessAbsent(sceneJson, CHARACTERS_KEY);
        if (storyboardSceneId != null) {
            Id sceneCanvasId = storyboardRepository.findSceneCanvasId(storyboardSceneId)
                    .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, storyboardSceneId.value()));
            Validate.isTrue(sceneCanvasId.equals(canvasId), CommunalErrorCode.INVALID_ARGUMENT,
                    "storyboardSceneId");
        }
    }

    private static void requireObjectUnlessAbsent(Map<String, Object> sceneJson, String key) {
        Object value = sceneJson.get(key);
        Validate.isTrue(value == null || value instanceof Map, CommunalErrorCode.INVALID_ARGUMENT,
                "sceneJson." + key);
    }

    private static void requireObjectListUnlessAbsent(Map<String, Object> sceneJson, String key) {
        Object value = sceneJson.get(key);
        boolean shaped = value == null || value instanceof List<?> list
                && list.stream().allMatch(Map.class::isInstance);
        Validate.isTrue(shaped, CommunalErrorCode.INVALID_ARGUMENT, "sceneJson." + key);
    }

    private Canvas requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }
}
