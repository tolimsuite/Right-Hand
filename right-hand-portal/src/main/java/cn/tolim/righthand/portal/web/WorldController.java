package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.world.WorldSceneService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.world.WorldScene;
import cn.tolim.righthand.request.dto.WorldSceneCreateRequest;
import cn.tolim.righthand.request.dto.WorldScenePageView;
import cn.tolim.righthand.request.dto.WorldSceneUpdateRequest;
import cn.tolim.righthand.request.dto.WorldSceneView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.CANVAS_WORLD_SCENES)
public class WorldController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final WorldSceneService worldSceneService;

    public WorldController(WorldSceneService worldSceneService) {
        this.worldSceneService = Validate.notNull(worldSceneService, "worldSceneService");
    }

    @Operation(summary = "创建世界场景")
    @PostMapping
    public ResponseEntity<WorldSceneView> create(@PathVariable("canvasId") String canvasId,
                                                 @Valid @RequestBody WorldSceneCreateRequest request) {
        WorldScene scene = worldSceneService.create(Id.of(canvasId), request.name(), request.sceneJson(),
                optionalId(request.storyboardSceneId()));
        return ResponseEntity.created(URI.create(sceneLocation(canvasId, scene.worldSceneId().value())))
                .body(WorldSceneView.of(scene));
    }

    @Operation(summary = "分页查询世界场景")
    @GetMapping
    public WorldScenePageView list(@PathVariable("canvasId") String canvasId,
                                   @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                   @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<WorldScene> found = worldSceneService.list(Id.of(canvasId), request);
        return new WorldScenePageView(found.items().stream().map(WorldSceneView::of).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询世界场景详情")
    @GetMapping("/{worldSceneId}")
    public WorldSceneView find(@PathVariable("canvasId") String canvasId,
                               @PathVariable("worldSceneId") String worldSceneId) {
        return WorldSceneView.of(worldSceneService.find(Id.of(canvasId), Id.of(worldSceneId)));
    }

    @Operation(summary = "替换世界场景")
    @PutMapping("/{worldSceneId}")
    public WorldSceneView replace(@PathVariable("canvasId") String canvasId,
                                  @PathVariable("worldSceneId") String worldSceneId,
                                  @Valid @RequestBody WorldSceneUpdateRequest request) {
        return WorldSceneView.of(worldSceneService.replace(Id.of(canvasId), Id.of(worldSceneId),
                request.name(), request.sceneJson(), optionalId(request.storyboardSceneId())));
    }

    @Operation(summary = "删除世界场景")
    @DeleteMapping("/{worldSceneId}")
    public ResponseEntity<Void> delete(@PathVariable("canvasId") String canvasId,
                                       @PathVariable("worldSceneId") String worldSceneId) {
        worldSceneService.delete(Id.of(canvasId), Id.of(worldSceneId));
        return ResponseEntity.noContent().build();
    }

    private static String sceneLocation(String canvasId, String worldSceneId) {
        return ApiRoutes.CANVASES + "/" + canvasId + "/world-scenes/" + worldSceneId;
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
