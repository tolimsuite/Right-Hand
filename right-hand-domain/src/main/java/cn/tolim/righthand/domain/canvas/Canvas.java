package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record Canvas(Id id, long version, List<CanvasNode> nodes, List<CanvasEdge> edges) {

    public Canvas {
        Validate.notNull(id, "id");
        Validate.range(version, "version", 0, Long.MAX_VALUE);
        nodes = List.copyOf(Validate.notNull(nodes, "nodes"));
        edges = List.copyOf(Validate.notNull(edges, "edges"));
        requireUnique(nodes.stream().map(CanvasNode::id).toList(), "nodeId");
        requireUnique(edges.stream().map(CanvasEdge::id).toList(), "edgeId");
        requireKnownEndpoints(nodes, edges);
    }

    private static void requireUnique(List<Id> ids, String field) {
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, field);
        }
    }

    private static void requireKnownEndpoints(List<CanvasNode> nodes, List<CanvasEdge> edges) {
        Set<Id> nodeIds = nodes.stream().map(CanvasNode::id).collect(Collectors.toUnmodifiableSet());
        for (CanvasEdge edge : edges) {
            if (!nodeIds.contains(edge.sourceNodeId()) || !nodeIds.contains(edge.targetNodeId())) {
                throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "edgeEndpoints");
            }
        }
    }
}
