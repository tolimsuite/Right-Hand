package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.canvas.CanvasNodeTypeDescriptor;

import java.util.List;

public record CanvasNodeTypesView(List<CanvasNodeTypeView> nodeTypes) {

    public static CanvasNodeTypesView of(List<CanvasNodeTypeDescriptor> descriptors) {
        return new CanvasNodeTypesView(descriptors.stream()
                .map(CanvasNodeTypesView::toView)
                .toList());
    }

    private static CanvasNodeTypeView toView(CanvasNodeTypeDescriptor descriptor) {
        return new CanvasNodeTypeView(descriptor.name(), descriptor.label(),
                descriptor.category().wireValue(),
                descriptor.mediaKind() == null ? null : descriptor.mediaKind().wireValue(),
                descriptor.resizable(), descriptor.connectable(),
                descriptor.defaultWidth(), descriptor.defaultHeight());
    }
}
