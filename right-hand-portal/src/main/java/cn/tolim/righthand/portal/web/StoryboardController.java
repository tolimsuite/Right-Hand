package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.storyboard.StoryboardService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;
import cn.tolim.righthand.request.dto.OrderRequest;
import cn.tolim.righthand.request.dto.StoryboardCreateRequest;
import cn.tolim.righthand.request.dto.StoryboardDetailView;
import cn.tolim.righthand.request.dto.StoryboardPageView;
import cn.tolim.righthand.request.dto.StoryboardSceneCreateRequest;
import cn.tolim.righthand.request.dto.StoryboardSceneUpdateRequest;
import cn.tolim.righthand.request.dto.StoryboardSceneView;
import cn.tolim.righthand.request.dto.StoryboardShotCreateRequest;
import cn.tolim.righthand.request.dto.StoryboardShotUpdateRequest;
import cn.tolim.righthand.request.dto.StoryboardShotView;
import cn.tolim.righthand.request.dto.StoryboardUpdateRequest;
import cn.tolim.righthand.request.dto.StoryboardView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.CANVAS_STORYBOARDS)
public class StoryboardController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final StoryboardService storyboardService;

    public StoryboardController(StoryboardService storyboardService) {
        this.storyboardService = Validate.notNull(storyboardService, "storyboardService");
    }

    @Operation(summary = "创建故事板")
    @PostMapping
    public ResponseEntity<StoryboardView> create(@PathVariable("canvasId") String canvasId,
                                                 @Valid @RequestBody StoryboardCreateRequest request) {
        Storyboard storyboard = storyboardService.create(Id.of(canvasId), request.title(), request.status());
        return ResponseEntity.created(URI.create(storyboardLocation(canvasId, storyboard.storyboardId().value())))
                .body(StoryboardView.of(storyboard));
    }

    @Operation(summary = "分页查询故事板")
    @GetMapping
    public StoryboardPageView list(@PathVariable("canvasId") String canvasId,
                                   @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                   @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<Storyboard> found = storyboardService.list(Id.of(canvasId), request);
        return new StoryboardPageView(found.items().stream().map(StoryboardView::of).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询故事板详情")
    @GetMapping("/{storyboardId}")
    public StoryboardDetailView find(@PathVariable("canvasId") String canvasId,
                                     @PathVariable("storyboardId") String storyboardId) {
        return toDetail(storyboardService.find(Id.of(canvasId), Id.of(storyboardId)));
    }

    @Operation(summary = "更新故事板")
    @PatchMapping("/{storyboardId}")
    public StoryboardView update(@PathVariable("canvasId") String canvasId,
                                 @PathVariable("storyboardId") String storyboardId,
                                 @Valid @RequestBody StoryboardUpdateRequest request) {
        return StoryboardView.of(storyboardService.update(Id.of(canvasId), Id.of(storyboardId), request.title(),
                request.status()));
    }

    @Operation(summary = "删除故事板")
    @DeleteMapping("/{storyboardId}")
    public ResponseEntity<Void> delete(@PathVariable("canvasId") String canvasId,
                                       @PathVariable("storyboardId") String storyboardId) {
        storyboardService.delete(Id.of(canvasId), Id.of(storyboardId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "新增故事板场景")
    @PostMapping("/{storyboardId}/scenes")
    public ResponseEntity<StoryboardSceneView> addScene(@PathVariable("canvasId") String canvasId,
                                                        @PathVariable("storyboardId") String storyboardId,
                                                        @Valid @RequestBody StoryboardSceneCreateRequest request) {
        StoryboardScene scene = storyboardService.addScene(Id.of(canvasId), Id.of(storyboardId), request.title(),
                request.summary(), request.shotJson());
        URI location = URI.create(storyboardLocation(canvasId, storyboardId) + "/scenes/"
                + scene.sceneId().value());
        return ResponseEntity.created(location).body(StoryboardSceneView.of(scene, List.of()));
    }

    @Operation(summary = "查询故事板场景详情")
    @GetMapping("/{storyboardId}/scenes/{sceneId}")
    public StoryboardSceneView findScene(@PathVariable("canvasId") String canvasId,
                                         @PathVariable("storyboardId") String storyboardId,
                                         @PathVariable("sceneId") String sceneId) {
        return toSceneView(storyboardService.findScene(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId)));
    }

    @Operation(summary = "更新故事板场景")
    @PatchMapping("/{storyboardId}/scenes/{sceneId}")
    public StoryboardSceneView updateScene(@PathVariable("canvasId") String canvasId,
                                           @PathVariable("storyboardId") String storyboardId,
                                           @PathVariable("sceneId") String sceneId,
                                           @Valid @RequestBody StoryboardSceneUpdateRequest request) {
        return toSceneView(storyboardService.updateScene(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId),
                request.title(), request.summary(), request.shotJson()));
    }

    @Operation(summary = "删除故事板场景")
    @DeleteMapping("/{storyboardId}/scenes/{sceneId}")
    public ResponseEntity<Void> deleteScene(@PathVariable("canvasId") String canvasId,
                                            @PathVariable("storyboardId") String storyboardId,
                                            @PathVariable("sceneId") String sceneId) {
        storyboardService.deleteScene(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "调整故事板场景顺序")
    @PutMapping("/{storyboardId}/scenes/order")
    public StoryboardDetailView reorderScenes(@PathVariable("canvasId") String canvasId,
                                              @PathVariable("storyboardId") String storyboardId,
                                              @Valid @RequestBody OrderRequest request) {
        return toDetail(storyboardService.reorderScenes(Id.of(canvasId), Id.of(storyboardId),
                identifiers(request)));
    }

    @Operation(summary = "新增场景镜头")
    @PostMapping("/{storyboardId}/scenes/{sceneId}/shots")
    public ResponseEntity<StoryboardShotView> addShot(@PathVariable("canvasId") String canvasId,
                                                      @PathVariable("storyboardId") String storyboardId,
                                                      @PathVariable("sceneId") String sceneId,
                                                      @Valid @RequestBody StoryboardShotCreateRequest request) {
        StoryboardShot shot = storyboardService.addShot(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId),
                request.prompt(), request.durationMs(), optionalId(request.referenceAssetId()),
                request.referenceUri(), request.status());
        URI location = URI.create(storyboardLocation(canvasId, storyboardId) + "/scenes/" + sceneId + "/shots/"
                + shot.shotId().value());
        return ResponseEntity.created(location).body(StoryboardShotView.of(shot));
    }

    @Operation(summary = "更新场景镜头")
    @PatchMapping("/{storyboardId}/scenes/{sceneId}/shots/{shotId}")
    public StoryboardSceneView updateShot(@PathVariable("canvasId") String canvasId,
                                          @PathVariable("storyboardId") String storyboardId,
                                          @PathVariable("sceneId") String sceneId,
                                          @PathVariable("shotId") String shotId,
                                          @Valid @RequestBody StoryboardShotUpdateRequest request) {
        return toSceneView(storyboardService.updateShot(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId),
                Id.of(shotId), request.prompt(), request.durationMs(), optionalId(request.referenceAssetId()),
                request.referenceUri(), request.status()));
    }

    @Operation(summary = "删除场景镜头")
    @DeleteMapping("/{storyboardId}/scenes/{sceneId}/shots/{shotId}")
    public ResponseEntity<Void> deleteShot(@PathVariable("canvasId") String canvasId,
                                           @PathVariable("storyboardId") String storyboardId,
                                           @PathVariable("sceneId") String sceneId,
                                           @PathVariable("shotId") String shotId) {
        storyboardService.deleteShot(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId), Id.of(shotId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "调整场景镜头顺序")
    @PutMapping("/{storyboardId}/scenes/{sceneId}/shots/order")
    public StoryboardSceneView reorderShots(@PathVariable("canvasId") String canvasId,
                                            @PathVariable("storyboardId") String storyboardId,
                                            @PathVariable("sceneId") String sceneId,
                                            @Valid @RequestBody OrderRequest request) {
        return toSceneView(storyboardService.reorderShots(Id.of(canvasId), Id.of(storyboardId), Id.of(sceneId),
                identifiers(request)));
    }

    private static StoryboardDetailView toDetail(StoryboardService.StoryboardDetail detail) {
        return StoryboardDetailView.of(detail.storyboard(), detail.scenes(), detail.shots());
    }

    private static StoryboardSceneView toSceneView(StoryboardService.SceneDetail detail) {
        return StoryboardSceneView.of(detail.scene(), detail.shots());
    }

    private static List<Id> identifiers(OrderRequest request) {
        return request.itemIds().stream().map(Id::of).toList();
    }

    private static String storyboardLocation(String canvasId, String storyboardId) {
        return ApiRoutes.CANVASES + "/" + canvasId + "/storyboards/" + storyboardId;
    }

    private static Id optionalId(String raw) {
        return raw == null ? null : Id.of(raw);
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
