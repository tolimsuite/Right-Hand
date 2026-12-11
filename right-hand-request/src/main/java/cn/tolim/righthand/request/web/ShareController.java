package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.request.api.CanvasView;
import cn.tolim.righthand.request.api.ShareCreateRequest;
import cn.tolim.righthand.request.api.ShareView;
import cn.tolim.righthand.request.api.SharesView;
import cn.tolim.righthand.request.share.CanvasShareService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class ShareController {

    private final CanvasShareService shareService;

    public ShareController(CanvasShareService shareService) {
        this.shareService = Validate.notNull(shareService, "shareService");
    }

    @PostMapping(path = ApiRoutes.CANVASES + "/{canvasId}/shares")
    public ResponseEntity<ShareView> create(@PathVariable("canvasId") String canvasId,
                                            @RequestBody(required = false) ShareCreateRequest request) {
        CanvasShare share = shareService.create(Id.of(canvasId),
                request == null ? null : request.expiresInSeconds());
        return ResponseEntity.created(URI.create(ApiRoutes.SHARES + "/" + share.shareId().value()))
                .body(ShareView.of(share));
    }

    @GetMapping(path = ApiRoutes.CANVASES + "/{canvasId}/shares")
    public SharesView list(@PathVariable("canvasId") String canvasId) {
        return new SharesView(shareService.list(Id.of(canvasId)).stream().map(ShareView::of).toList());
    }

    @DeleteMapping(path = ApiRoutes.SHARES + "/{shareId}")
    public ResponseEntity<Void> revoke(@PathVariable("shareId") String shareId) {
        shareService.revoke(Id.of(shareId));
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = ApiRoutes.SHARES + "/{token}")
    public CanvasView resolve(@PathVariable("token") String token) {
        CanvasShareService.ResolvedShare resolved = shareService.resolve(token);
        return toView(resolved.canvas(), resolved.document());
    }

    private static CanvasView toView(Canvas canvas, CanvasDocument document) {
        return new CanvasView(canvas.id().value(), document.title(), canvas.version(), document.viewport(),
                canvas.nodes().stream().map(ShareController::toView).toList(),
                canvas.edges().stream().map(ShareController::toView).toList());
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
