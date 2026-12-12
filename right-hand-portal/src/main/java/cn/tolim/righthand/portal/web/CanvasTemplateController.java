package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.template.CanvasTemplateService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.request.dto.CanvasView;
import cn.tolim.righthand.request.dto.TemplateCreateRequest;
import cn.tolim.righthand.request.dto.TemplatePageView;
import cn.tolim.righthand.request.dto.TemplateView;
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
@RequestMapping(ApiRoutes.CANVAS_TEMPLATES)
public class CanvasTemplateController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final CanvasTemplateService templateService;

    public CanvasTemplateController(CanvasTemplateService templateService) {
        this.templateService = Validate.notNull(templateService, "templateService");
    }

    @Operation(summary = "从画布创建模板")
    @PostMapping
    public ResponseEntity<TemplateView> create(@Valid @RequestBody TemplateCreateRequest request) {
        CanvasTemplate template = templateService.create(Id.of(request.sourceCanvasId()), request.name(),
                request.description(), request.category());
        return ResponseEntity.created(URI.create(ApiRoutes.CANVAS_TEMPLATES + "/" + template.templateId().value()))
                .body(TemplateView.of(template));
    }

    @Operation(summary = "分页查询模板列表")
    @GetMapping
    public TemplatePageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                 @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<CanvasTemplate> found = templateService.list(request);
        return new TemplatePageView(found.items().stream().map(TemplateView::of).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询模板详情")
    @GetMapping("/{templateId}")
    public TemplateView find(@PathVariable("templateId") String templateId) {
        return TemplateView.of(templateService.find(Id.of(templateId)));
    }

    @Operation(summary = "删除模板")
    @DeleteMapping("/{templateId}")
    public ResponseEntity<Void> delete(@PathVariable("templateId") String templateId) {
        templateService.delete(Id.of(templateId));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "用模板实例化新画布")
    @PostMapping("/{templateId}/instantiate")
    public ResponseEntity<CanvasView> instantiate(@PathVariable("templateId") String templateId) {
        CanvasTemplateService.InstantiatedCanvas instantiated = templateService.instantiate(Id.of(templateId));
        Canvas canvas = instantiated.canvas();
        return ResponseEntity.created(URI.create(ApiRoutes.CANVASES + "/" + canvas.id().value()))
                .body(toView(canvas, instantiated.document()));
    }

    private static CanvasView toView(Canvas canvas, CanvasDocument document) {
        return new CanvasView(canvas.id().value(), document.title(), canvas.version(), document.viewport(),
                canvas.nodes().stream().map(CanvasTemplateController::toView).toList(),
                canvas.edges().stream().map(CanvasTemplateController::toView).toList());
    }

    private static CanvasView.NodeView toView(CanvasNode node) {
        return new CanvasView.NodeView(node.id().value(), node.type(), node.x(), node.y(), node.width(),
                node.height(), node.data());
    }

    private static CanvasView.EdgeView toView(CanvasEdge edge) {
        return new CanvasView.EdgeView(edge.id().value(), edge.sourceNodeId().value(),
                edge.targetNodeId().value(), edge.type(), edge.data());
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
