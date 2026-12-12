package cn.tolim.righthand.canvas.storyboard;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardRepository;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;
import cn.tolim.righthand.domain.storyboard.StoryboardShotStatus;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public final class StoryboardService {

    private final CanvasRepository canvasRepository;
    private final StoryboardRepository storyboardRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public StoryboardService(CanvasRepository canvasRepository, StoryboardRepository storyboardRepository,
                             ObjectMapper objectMapper, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.storyboardRepository = Validate.notNull(storyboardRepository, "storyboardRepository");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.clock = Validate.notNull(clock, "clock");
    }

    public Storyboard create(Id canvasId, String title, String status) {
        requireCanvas(canvasId);
        Instant now = clock.instant();
        StoryboardStatus resolvedStatus = status == null ? StoryboardStatus.DRAFT
                : StoryboardStatus.fromWire(status);
        Storyboard storyboard = new Storyboard(Id.generate(), canvasId, title, resolvedStatus, now, now);
        storyboardRepository.save(storyboard);
        return storyboard;
    }

    public PageResponse<Storyboard> list(Id canvasId, PageRequest page) {
        Validate.notNull(page, "page");
        requireCanvas(canvasId);
        return PageResponse.of(storyboardRepository.findByCanvas(canvasId, page.size(), (int) page.offset()),
                storyboardRepository.countByCanvas(canvasId), page);
    }

    public StoryboardDetail find(Id canvasId, Id storyboardId) {
        Storyboard storyboard = requireStoryboard(canvasId, storyboardId);
        return new StoryboardDetail(storyboard, storyboardRepository.findScenes(storyboardId),
                storyboardRepository.findShotsByStoryboard(storyboardId));
    }

    public Storyboard update(Id canvasId, Id storyboardId, String title, String status) {
        Storyboard storyboard = requireStoryboard(canvasId, storyboardId);
        String resolvedTitle = title == null ? storyboard.title() : title;
        StoryboardStatus resolvedStatus = status == null ? storyboard.status()
                : StoryboardStatus.fromWire(status);
        Storyboard updated = storyboard.renamed(resolvedTitle, resolvedStatus, clock.instant());
        storyboardRepository.update(updated);
        return updated;
    }

    public void delete(Id canvasId, Id storyboardId) {
        requireStoryboard(canvasId, storyboardId);
        if (!storyboardRepository.delete(canvasId, storyboardId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, storyboardId.value());
        }
    }

    public StoryboardScene addScene(Id canvasId, Id storyboardId, String title, String summary,
                                    Map<String, Object> shotJson) {
        requireStoryboard(canvasId, storyboardId);
        SceneJsonDocument.requireWithinSize(shotJson, objectMapper, "shotJson");
        Instant now = clock.instant();
        int ordinal = storyboardRepository.maxSceneOrdinal(storyboardId) + 1;
        StoryboardScene scene = new StoryboardScene(Id.generate(), storyboardId, ordinal, title, summary, shotJson,
                now, now);
        storyboardRepository.saveScene(scene);
        return scene;
    }

    public SceneDetail findScene(Id canvasId, Id storyboardId, Id sceneId) {
        requireStoryboard(canvasId, storyboardId);
        return new SceneDetail(requireScene(storyboardId, sceneId), storyboardRepository.findShots(sceneId));
    }

    public SceneDetail updateScene(Id canvasId, Id storyboardId, Id sceneId, String title, String summary,
                                   Map<String, Object> shotJson) {
        requireStoryboard(canvasId, storyboardId);
        StoryboardScene scene = requireScene(storyboardId, sceneId);
        if (shotJson != null) {
            SceneJsonDocument.requireWithinSize(shotJson, objectMapper, "shotJson");
        }
        StoryboardScene updated = scene.revised(title == null ? scene.title() : title,
                summary == null ? scene.summary() : summary,
                shotJson == null ? scene.shotJson() : shotJson, clock.instant());
        storyboardRepository.updateScene(updated);
        return new SceneDetail(updated, storyboardRepository.findShots(sceneId));
    }

    public void deleteScene(Id canvasId, Id storyboardId, Id sceneId) {
        requireStoryboard(canvasId, storyboardId);
        requireScene(storyboardId, sceneId);
        if (!storyboardRepository.deleteScene(storyboardId, sceneId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, sceneId.value());
        }
    }

    public StoryboardDetail reorderScenes(Id canvasId, Id storyboardId, List<Id> orderedSceneIds) {
        requireStoryboard(canvasId, storyboardId);
        List<Id> existing = storyboardRepository.findScenes(storyboardId).stream()
                .map(StoryboardScene::sceneId)
                .toList();
        requireSameSet(existing, orderedSceneIds, "sceneIds");
        for (int index = 0; index < orderedSceneIds.size(); index++) {
            storyboardRepository.updateSceneOrdinal(orderedSceneIds.get(index), index);
        }
        return find(canvasId, storyboardId);
    }

    public StoryboardShot addShot(Id canvasId, Id storyboardId, Id sceneId, String prompt, Long durationMs,
                                  Id referenceAssetId, String referenceUri, String status) {
        requireStoryboard(canvasId, storyboardId);
        requireScene(storyboardId, sceneId);
        Instant now = clock.instant();
        int ordinal = storyboardRepository.maxShotOrdinal(sceneId) + 1;
        StoryboardShot shot = new StoryboardShot(Id.generate(), sceneId, ordinal, prompt,
                durationMs == null ? 0 : durationMs, referenceAssetId, referenceUri,
                status == null ? StoryboardShotStatus.DRAFT : StoryboardShotStatus.fromWire(status), now, now);
        storyboardRepository.saveShot(shot);
        return shot;
    }

    public SceneDetail updateShot(Id canvasId, Id storyboardId, Id sceneId, Id shotId, String prompt,
                                  Long durationMs, Id referenceAssetId, String referenceUri, String status) {
        requireStoryboard(canvasId, storyboardId);
        StoryboardScene scene = requireScene(storyboardId, sceneId);
        StoryboardShot shot = storyboardRepository.findShotById(sceneId, shotId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, shotId.value()));
        StoryboardShot updated = shot.revised(prompt == null ? shot.prompt() : prompt,
                durationMs == null ? shot.durationMs() : durationMs,
                referenceAssetId == null ? shot.referenceAssetId() : referenceAssetId,
                referenceUri == null ? shot.referenceUri() : referenceUri,
                status == null ? shot.status() : StoryboardShotStatus.fromWire(status), clock.instant());
        storyboardRepository.updateShot(updated);
        return new SceneDetail(scene, storyboardRepository.findShots(sceneId));
    }

    public void deleteShot(Id canvasId, Id storyboardId, Id sceneId, Id shotId) {
        requireStoryboard(canvasId, storyboardId);
        requireScene(storyboardId, sceneId);
        if (!storyboardRepository.deleteShot(sceneId, shotId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, shotId.value());
        }
    }

    public SceneDetail reorderShots(Id canvasId, Id storyboardId, Id sceneId, List<Id> orderedShotIds) {
        requireStoryboard(canvasId, storyboardId);
        StoryboardScene scene = requireScene(storyboardId, sceneId);
        List<Id> existing = storyboardRepository.findShots(sceneId).stream()
                .map(StoryboardShot::shotId)
                .toList();
        requireSameSet(existing, orderedShotIds, "shotIds");
        for (int index = 0; index < orderedShotIds.size(); index++) {
            storyboardRepository.updateShotOrdinal(orderedShotIds.get(index), index);
        }
        return new SceneDetail(scene, storyboardRepository.findShots(sceneId));
    }

    private Canvas requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }

    private Storyboard requireStoryboard(Id canvasId, Id storyboardId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(storyboardId, "storyboardId");
        return storyboardRepository.findById(canvasId, storyboardId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, storyboardId.value()));
    }

    private StoryboardScene requireScene(Id storyboardId, Id sceneId) {
        Validate.notNull(sceneId, "sceneId");
        return storyboardRepository.findSceneById(storyboardId, sceneId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, sceneId.value()));
    }

    private static void requireSameSet(List<Id> existing, List<Id> requested, String field) {
        Validate.notNull(requested, field);
        boolean complete = new HashSet<>(requested).size() == requested.size()
                && new HashSet<>(existing).equals(new HashSet<>(requested));
        Validate.isTrue(complete, CommunalErrorCode.INVALID_ARGUMENT, field);
    }

    public record StoryboardDetail(Storyboard storyboard, List<StoryboardScene> scenes,
                                   List<StoryboardShot> shots) {

        public StoryboardDetail {
            Validate.notNull(storyboard, "storyboard");
            scenes = List.copyOf(Validate.notNull(scenes, "scenes"));
            shots = List.copyOf(Validate.notNull(shots, "shots"));
        }
    }

    public record SceneDetail(StoryboardScene scene, List<StoryboardShot> shots) {

        public SceneDetail {
            Validate.notNull(scene, "scene");
            shots = List.copyOf(Validate.notNull(shots, "shots"));
        }
    }
}
