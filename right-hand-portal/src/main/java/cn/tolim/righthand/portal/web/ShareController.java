package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.request.dto.CanvasView;
import cn.tolim.righthand.request.dto.ShareCreateRequest;
import cn.tolim.righthand.request.dto.ShareView;
import cn.tolim.righthand.request.dto.SharesView;
import cn.tolim.righthand.canvas.transfer.CanvasShareService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
public class ShareController {

    private final CanvasShareService shareService;

    public ShareController(CanvasShareService shareService) {
        this.shareService = Validate.notNull(shareService, "shareService");
    }

    @Operation(summary = "创建画布分享链接")
    @PostMapping(path = ApiRoutes.CANVASES + "/{canvasId}/shares")
    public ResponseEntity<ShareView> create(@PathVariable("canvasId") String canvasId,
                                            @RequestBody(required = false) ShareCreateRequest request) {
        CanvasShare share = shareService.create(Id.of(canvasId),
                request == null ? null : request.expiresInSeconds(),
                request == null ? CanvasShareField.all() : shareFields(request.fields()));
        return ResponseEntity.created(URI.create(ApiRoutes.SHARES + "/" + share.shareId().value()))
                .body(ShareView.of(share));
    }

    @Operation(summary = "查询画布分享链接")
    @GetMapping(path = ApiRoutes.CANVASES + "/{canvasId}/shares")
    public SharesView list(@PathVariable("canvasId") String canvasId) {
        return new SharesView(shareService.list(Id.of(canvasId)).stream().map(ShareView::of).toList());
    }

    @Operation(summary = "撤销分享链接")
    @DeleteMapping(path = ApiRoutes.SHARES + "/{shareId}")
    public ResponseEntity<Void> revoke(@PathVariable("shareId") String shareId) {
        shareService.revoke(Id.of(shareId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "通过分享令牌解析画布")
    @GetMapping(path = ApiRoutes.SHARES + "/{token}")
    public CanvasView resolve(@PathVariable("token") String token) {
        return toView(shareService.resolve(token));
    }

    private static Set<CanvasShareField> shareFields(List<String> fields) {
        if (fields == null) {
            return CanvasShareField.all();
        }
        EnumSet<CanvasShareField> parsed = EnumSet.noneOf(CanvasShareField.class);
        for (String field : fields) {
            parsed.add(CanvasShareField.fromWire(field));
        }
        return parsed;
    }

    private static CanvasView toView(CanvasShareService.ResolvedShare resolved) {
        CanvasShare share = resolved.share();
        Canvas canvas = resolved.canvas();
        CanvasDocument document = resolved.document();
        return new CanvasView(canvas.id().value(),
                share.exposes(CanvasShareField.TITLE) ? document.title() : null,
                canvas.version(),
                share.exposes(CanvasShareField.VIEWPORT) ? document.viewport() : null,
                share.exposes(CanvasShareField.NODES)
                        ? canvas.nodes().stream().map(ShareController::toView).toList()
                        : List.of(),
                share.exposes(CanvasShareField.EDGES)
                        ? canvas.edges().stream().map(ShareController::toView).toList()
                        : List.of());
    }

    private static CanvasView.NodeView toView(CanvasNode node) {
        return new CanvasView.NodeView(node.id().value(), node.type(), node.x(), node.y(), node.width(),
                node.height(), node.data());
    }

    private static CanvasView.EdgeView toView(CanvasEdge edge) {
        return new CanvasView.EdgeView(edge.id().value(), edge.sourceNodeId().value(),
                edge.targetNodeId().value(), edge.type(), edge.data());
    }
}
