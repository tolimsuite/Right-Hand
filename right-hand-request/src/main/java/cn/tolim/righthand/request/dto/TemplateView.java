package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.canvas.CanvasTemplate;

public record TemplateView(String templateId, String name, String description, String category,
                           String documentTitle, int nodeCount, int edgeCount, String createdAt) {

    public static TemplateView of(CanvasTemplate template) {
        return new TemplateView(template.templateId().value(), template.name(), template.description(),
                template.category(), template.document().title(), template.snapshot().nodes().size(),
                template.snapshot().edges().size(), template.createdAt().toString());
    }
}
