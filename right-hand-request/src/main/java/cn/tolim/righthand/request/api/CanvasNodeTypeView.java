package cn.tolim.righthand.request.api;

public record CanvasNodeTypeView(String name, String label, String category, String mediaKind,
                                 boolean resizable, boolean connectable, double defaultWidth,
                                 double defaultHeight) {
}
