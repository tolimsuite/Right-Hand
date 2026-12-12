package cn.tolim.righthand.request.dto;

import java.util.List;
import java.util.Map;

public record CanvasView(String canvasId, String title, long version, Map<String, Object> viewport,
                         List<NodeView> nodes, List<EdgeView> edges) {

    public record NodeView(String id, String type, double x, double y, double width, double height,
                           Map<String, Object> data) {
    }

    public record EdgeView(String id, String sourceNodeId, String targetNodeId, String type,
                           Map<String, Object> data) {
    }
}
