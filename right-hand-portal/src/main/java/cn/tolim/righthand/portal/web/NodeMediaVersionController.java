package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.node.NodeMediaVersionService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.request.dto.MediaVersionCreateRequest;
import cn.tolim.righthand.request.dto.MediaVersionPageView;
import cn.tolim.righthand.request.dto.MediaVersionView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES + "/{canvasId}/nodes/{nodeId}/media-versions")
public class NodeMediaVersionController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final NodeMediaVersionService versionService;

    public NodeMediaVersionController(NodeMediaVersionService versionService) {
        this.versionService = Validate.notNull(versionService, "versionService");
    }

    @Operation(summary = "记录节点媒体版本")
    @PostMapping
    public ResponseEntity<MediaVersionView> record(@PathVariable("canvasId") String canvasId,
                                                   @PathVariable("nodeId") String nodeId,
                                                   @Valid @RequestBody MediaVersionCreateRequest request) {
        NodeMediaVersion version = versionService.record(Id.of(canvasId), Id.of(nodeId),
                Id.of(request.assetId()), request.mediaType(), request.createdBy());
        URI location = URI.create(ApiRoutes.CANVASES + "/" + canvasId + "/nodes/" + nodeId
                + "/media-versions/" + version.mediaVersionId().value());
        return ResponseEntity.created(location).body(MediaVersionView.of(version));
    }

    @Operation(summary = "分页查询节点媒体版本")
    @GetMapping
    public MediaVersionPageView list(@PathVariable("canvasId") String canvasId,
                                     @PathVariable("nodeId") String nodeId,
                                     @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                     @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<NodeMediaVersion> found = versionService.list(Id.of(canvasId), Id.of(nodeId), request);
        return new MediaVersionPageView(found.items().stream().map(MediaVersionView::of).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
