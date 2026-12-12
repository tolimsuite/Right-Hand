package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.collaboration.CanvasCommentService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import cn.tolim.righthand.request.dto.CommentCreateRequest;
import cn.tolim.righthand.request.dto.CommentPageView;
import cn.tolim.righthand.request.dto.CommentView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping(ApiRoutes.CANVASES + "/{canvasId}/comments")
public class CanvasCommentController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final CanvasCommentService commentService;

    public CanvasCommentController(CanvasCommentService commentService) {
        this.commentService = Validate.notNull(commentService, "commentService");
    }

    @Operation(summary = "创建评论或回复")
    @PostMapping
    public ResponseEntity<CommentView> create(@PathVariable("canvasId") String canvasId,
                                              @Valid @RequestBody CommentCreateRequest request) {
        CanvasComment comment = request.parentId() == null
                ? commentService.create(Id.of(canvasId), optionalId(request.nodeId()),
                        request.authorId(), request.body())
                : commentService.reply(Id.of(canvasId), Id.of(request.parentId()),
                        request.authorId(), request.body());
        return ResponseEntity.created(commentLocation(canvasId, comment.commentId().value()))
                .body(CommentView.of(comment));
    }

    @Operation(summary = "分页查询画布评论")
    @GetMapping
    public CommentPageView list(@PathVariable("canvasId") String canvasId,
                                @RequestParam(name = "nodeId", required = false) String nodeId,
                                @RequestParam(name = "status", required = false) String status,
                                @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<CanvasComment> found = commentService.list(Id.of(canvasId), optionalId(nodeId),
                status == null ? null : CanvasCommentStatus.fromWire(status), request);
        return new CommentPageView(found.items().stream().map(CommentView::of).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "标记评论为已解决")
    @PostMapping("/{commentId}/resolve")
    public CommentView resolve(@PathVariable("canvasId") String canvasId,
                               @PathVariable("commentId") String commentId) {
        return CommentView.of(commentService.resolve(Id.of(canvasId), Id.of(commentId)));
    }

    @Operation(summary = "删除评论")
    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(@PathVariable("canvasId") String canvasId,
                                       @PathVariable("commentId") String commentId) {
        commentService.delete(Id.of(canvasId), Id.of(commentId));
        return ResponseEntity.noContent().build();
    }

    private static URI commentLocation(String canvasId, String commentId) {
        return URI.create(ApiRoutes.CANVASES + "/" + canvasId + "/comments/" + commentId);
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
