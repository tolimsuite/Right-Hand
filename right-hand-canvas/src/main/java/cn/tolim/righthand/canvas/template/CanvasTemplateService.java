package cn.tolim.righthand.canvas.template;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.domain.canvas.CanvasTemplateRepository;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasTemplateService {

    private final CanvasRepository canvasRepository;
    private final CanvasDocumentRepository documentRepository;
    private final CanvasTemplateRepository templateRepository;
    private final Clock clock;

    public CanvasTemplateService(CanvasRepository canvasRepository, CanvasDocumentRepository documentRepository,
                                 CanvasTemplateRepository templateRepository, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.templateRepository = Validate.notNull(templateRepository, "templateRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public CanvasTemplate create(Id canvasId, String name, String description, String category) {
        Canvas canvas = requireCanvas(canvasId);
        CanvasDocument document = documentRepository.findByCanvasId(canvasId)
                .orElseGet(CanvasDocument::empty);
        Id templateId = Id.generate();
        CanvasTemplate template = new CanvasTemplate(templateId, name, description, category,
                new Canvas(templateId, 0, canvas.nodes(), canvas.edges()), document, clock.instant());
        templateRepository.save(template);
        return template;
    }

    public PageResponse<CanvasTemplate> list(PageRequest page) {
        Validate.notNull(page, "page");
        return PageResponse.of(templateRepository.findAll(page.size(), (int) page.offset()),
                templateRepository.count(), page);
    }

    public CanvasTemplate find(Id templateId) {
        Validate.notNull(templateId, "templateId");
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, templateId.value()));
    }

    public boolean delete(Id templateId) {
        Validate.notNull(templateId, "templateId");
        return templateRepository.delete(templateId);
    }

    public InstantiatedCanvas instantiate(Id templateId) {
        CanvasTemplate template = find(templateId);
        Map<Id, Id> nodeIds = new LinkedHashMap<>();
        for (CanvasNode node : template.snapshot().nodes()) {
            nodeIds.put(node.id(), Id.generate());
        }
        List<CanvasNode> nodes = template.snapshot().nodes().stream()
                .map(node -> new CanvasNode(nodeIds.get(node.id()), node.type(), node.x(), node.y(),
                        node.width(), node.height(), node.data()))
                .toList();
        List<CanvasEdge> edges = template.snapshot().edges().stream()
                .map(edge -> new CanvasEdge(Id.generate(), nodeIds.get(edge.sourceNodeId()),
                        nodeIds.get(edge.targetNodeId()), edge.type(), edge.data()))
                .toList();
        Canvas canvas = new Canvas(Id.generate(), 0, nodes, edges);
        CanvasDocument document = new CanvasDocument(template.document().title(),
                template.document().viewport());
        canvasRepository.save(canvas, -1);
        documentRepository.save(canvas.id(), document, -1);
        return new InstantiatedCanvas(canvas, document);
    }

    private Canvas requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }

    public record InstantiatedCanvas(Canvas canvas, CanvasDocument document) {

        public InstantiatedCanvas {
            Validate.notNull(canvas, "canvas");
            Validate.notNull(document, "document");
        }
    }
}
