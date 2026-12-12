// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import cn.tolim.righthand.canvas.snapshot.SnapshotHasher;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

final class OperationBatchValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> PATCH_PARAMS = Set.of("patch", "before");
    private static final String CONNECTION_OPERATION_PREFIX = "connection.";

    private final SnapshotHasher snapshotHasher;

    OperationBatchValidator(SnapshotHasher snapshotHasher) {
        this.snapshotHasher = Validate.notNull(snapshotHasher, "snapshotHasher");
    }

    static Optional<String> batchConflict(List<Operation> operations) {
        Operation first = operations.getFirst();
        for (Operation operation : operations) {
            if (!operation.target().canvasId().equals(first.target().canvasId())) {
                return Optional.of("canvasId");
            }
            if (operation.canvasVersion() != first.canvasVersion()) {
                return Optional.of("canvasVersion");
            }
        }
        return Optional.empty();
    }

    static void requirePresent(List<Operation> operations) {
        Validate.isTrue(operations != null && !operations.isEmpty(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "operations");
    }

    void requireUniformBatch(List<Operation> operations) {
        requirePresent(operations);
        Optional<String> conflict = batchConflict(operations);
        if (conflict.isPresent()) {
            throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, conflict.get());
        }
    }

    static boolean versionMatches(Canvas canvas, long operationVersion) {
        return canvas.version() == operationVersion;
    }

    void verifyVersion(Canvas canvas, long operationVersion) {
        if (!versionMatches(canvas, operationVersion)) {
            throw new BizException(CanvasErrorCode.VERSION_CONFLICT, operationVersion, canvas.version());
        }
    }

    void verifyPreconditions(Operation operation, Canvas canvas) {
        OperationPreconditions preconditions = operation.preconditions();
        if (preconditions == null) {
            return;
        }
        if (preconditions.snapshotHash() != null
                && !preconditions.snapshotHash().equals(snapshotHasher.hash(canvas))) {
            throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, "snapshotHash");
        }
        if (preconditions.fields() == null) {
            return;
        }
        if (operation.type().startsWith(CONNECTION_OPERATION_PREFIX)) {
            verifyEdgeFields(operation, canvas.edges(), preconditions.fields());
            return;
        }
        CanvasNode node = requireTargetNode(operation, canvas.nodes());
        for (FieldPrecondition field : preconditions.fields()) {
            if (!satisfies(node, field)) {
                throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, field.path());
            }
        }
    }

    private static void verifyEdgeFields(Operation operation, List<CanvasEdge> edges,
                                         List<FieldPrecondition> fields) {
        Id elementId = operation.target().elementId();
        Validate.isTrue(elementId != null, CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId");
        CanvasEdge edge = findEdge(edges, elementId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.PRECONDITION_FAILED, "elementId"));
        for (FieldPrecondition field : fields) {
            if (!LeafPathPatch.matches(LeafPathPatch.read(edge, field.path()), field.expected())) {
                throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, field.path());
            }
        }
    }

    private static CanvasNode requireTargetNode(Operation operation, List<CanvasNode> nodes) {
        Id elementId = operation.target().elementId();
        Validate.isTrue(elementId != null, CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId");
        return findNode(nodes, elementId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.PRECONDITION_FAILED, "elementId"));
    }

    private static boolean satisfies(CanvasNode node, FieldPrecondition field) {
        return LeafPathPatch.matches(LeafPathPatch.read(node, field.path()), field.expected());
    }

    void applyOperation(Operation operation, List<CanvasNode> nodes, List<CanvasEdge> edges) {
        switch (operation.type()) {
            case "element.add" -> addElement(operation, nodes);
            case "element.update" -> updateElement(operation, nodes);
            case "element.move" -> moveElement(operation, nodes);
            case "element.remove" -> removeElement(operation, nodes, edges);
            case "connection.add" -> addConnection(operation, nodes, edges);
            case "connection.update" -> updateConnection(operation, edges);
            case "connection.remove" -> removeConnection(operation, edges);
            case "canvas.update" -> CanvasDocumentPatch.requireShape(operation);
            default -> throw new BizException(CanvasErrorCode.UNKNOWN_OPERATION_TYPE, operation.type());
        }
    }

    CanvasDocument applyDocumentUpdate(Operation operation, CanvasDocument document) {
        return CanvasDocumentPatch.apply(operation, document);
    }

    private static void addElement(Operation operation, List<CanvasNode> nodes) {
        CanvasNode node = payloadParam(operation, "node", CanvasNode.class);
        Optional<CanvasNode> existing = findNode(nodes, node.id());
        if (existing.isEmpty()) {
            nodes.add(node);
            return;
        }
        Validate.isTrue(sameContent(existing.get(), node), CanvasErrorCode.PRECONDITION_FAILED, "node");
    }

    private static <T> T payloadParam(Operation operation, String key, Class<T> type) {
        Object payload = operation.params().get(key);
        Validate.isTrue(payload instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, key);
        try {
            return MAPPER.convertValue(payload, type);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, exception, key);
        }
    }

    private static boolean sameContent(CanvasNode left, CanvasNode right) {
        return left.type().equals(right.type())
                && Double.compare(left.x(), right.x()) == 0
                && Double.compare(left.y(), right.y()) == 0
                && Double.compare(left.width(), right.width()) == 0
                && Double.compare(left.height(), right.height()) == 0
                && LeafPathPatch.jsonEquals(left.data(), right.data());
    }

    private static boolean sameContent(CanvasEdge left, CanvasEdge right) {
        return left.sourceNodeId().equals(right.sourceNodeId())
                && left.targetNodeId().equals(right.targetNodeId())
                && left.type().equals(right.type())
                && LeafPathPatch.jsonEquals(left.data(), right.data());
    }

    private static void updateElement(Operation operation, List<CanvasNode> nodes) {
        Map<String, Object> params = operation.params();
        if (params.containsKey("patch") || params.containsKey("before")) {
            patchElement(operation, nodes);
            return;
        }
        CanvasNode existing = requireElement(operation, nodes);
        Map<String, Object> data = new LinkedHashMap<>(existing.data());
        Object dataParam = params.get("data");
        if (dataParam != null) {
            Validate.isTrue(dataParam instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, "data");
            @SuppressWarnings("unchecked")
            Map<String, Object> patch = (Map<String, Object>) dataParam;
            data.putAll(patch);
        }
        nodes.set(nodes.indexOf(existing), new CanvasNode(existing.id(), existing.type(),
                numberParam(params, "x", existing.x()),
                numberParam(params, "y", existing.y()),
                numberParam(params, "width", existing.width()),
                numberParam(params, "height", existing.height()),
                data));
    }

    private static void patchElement(Operation operation, List<CanvasNode> nodes) {
        CanvasNode existing = requireElement(operation, nodes);
        Map<String, Object> patch = patchParam(operation);
        Map<String, Object> before = baselineParam(operation);
        for (Map.Entry<String, Object> assertion : before.entrySet()) {
            Validate.isTrue(!"id".equals(assertion.getKey()),
                    CanvasErrorCode.INVALID_OPERATION_BATCH, assertion.getKey());
            if (assertionSatisfied(LeafPathPatch.read(existing, assertion.getKey()),
                    patch, assertion.getKey(), assertion.getValue())) {
                continue;
            }
            throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, assertion.getKey());
        }
        CanvasNode patched = existing;
        for (String path : patch.keySet().stream().sorted().toList()) {
            patched = LeafPathPatch.write(patched, path, patch.get(path));
        }
        nodes.set(nodes.indexOf(existing), patched);
    }

    private static Map<String, Object> patchParam(Operation operation) {
        Validate.isTrue(operation.params().keySet().equals(PATCH_PARAMS),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "params");
        Map<String, Object> patch = mapParam(operation.params(), "patch");
        Validate.isTrue(!patch.isEmpty(), CanvasErrorCode.INVALID_OPERATION_BATCH, "patch");
        return patch;
    }

    private static Map<String, Object> baselineParam(Operation operation) {
        Map<String, Object> before = mapParam(operation.params(), "before");
        Validate.isTrue(!before.isEmpty(), CanvasErrorCode.INVALID_OPERATION_BATCH, "before");
        return before;
    }

    private static boolean assertionSatisfied(Optional<Object> actual, Map<String, Object> patch,
                                              String path, Object expected) {
        if (LeafPathPatch.matches(actual, expected)) {
            return true;
        }
        return patch.containsKey(path) && LeafPathPatch.matches(actual, patch.get(path));
    }

    private static Map<String, Object> mapParam(Map<String, Object> params, String key) {
        Object value = params.get(key);
        Validate.isTrue(value instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, key);
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) value;
        return map;
    }

    private static void moveElement(Operation operation, List<CanvasNode> nodes) {
        CanvasNode existing = requireElement(operation, nodes);
        Object x = operation.params().get("x");
        Object y = operation.params().get("y");
        Validate.isTrue(x instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, "x");
        Validate.isTrue(y instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, "y");
        nodes.set(nodes.indexOf(existing), new CanvasNode(existing.id(), existing.type(),
                ((Number) x).doubleValue(), ((Number) y).doubleValue(),
                existing.width(), existing.height(), existing.data()));
    }

    private static void removeElement(Operation operation, List<CanvasNode> nodes, List<CanvasEdge> edges) {
        CanvasNode existing = requireElement(operation, nodes);
        Object expected = operation.params().get("expected");
        if (expected != null) {
            Validate.isTrue(expected instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
            verifyBaseline(existing, (Map<?, ?>) expected);
        }
        nodes.remove(existing);
        edges.removeIf(edge -> edge.sourceNodeId().equals(existing.id())
                || edge.targetNodeId().equals(existing.id()));
    }

    private static void verifyBaseline(CanvasNode node, Map<?, ?> baseline) {
        Validate.isTrue(!baseline.isEmpty(), CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
        for (Map.Entry<?, ?> entry : baseline.entrySet()) {
            Validate.isTrue(entry.getKey() instanceof String,
                    CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
            String path = (String) entry.getKey();
            if (!LeafPathPatch.matches(LeafPathPatch.read(node, path), entry.getValue())) {
                throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, path);
            }
        }
    }

    private static void addConnection(Operation operation, List<CanvasNode> nodes, List<CanvasEdge> edges) {
        CanvasEdge edge = payloadParam(operation, "edge", CanvasEdge.class);
        requireEndpoints(nodes, edge);
        Optional<CanvasEdge> existing = findEdge(edges, edge.id());
        if (existing.isEmpty()) {
            edges.add(edge);
            return;
        }
        Validate.isTrue(sameContent(existing.get(), edge), CanvasErrorCode.PRECONDITION_FAILED, "edge");
    }

    private static void requireEndpoints(List<CanvasNode> nodes, CanvasEdge edge) {
        Validate.isTrue(findNode(nodes, edge.sourceNodeId()).isPresent()
                        && findNode(nodes, edge.targetNodeId()).isPresent(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "edge");
    }

    private static void updateConnection(Operation operation, List<CanvasEdge> edges) {
        CanvasEdge existing = requireEdge(operation, edges);
        Map<String, Object> patch = patchParam(operation);
        Map<String, Object> before = baselineParam(operation);
        for (Map.Entry<String, Object> assertion : before.entrySet()) {
            LeafPathPatch.requireWritableEdgePath(assertion.getKey());
            if (assertionSatisfied(LeafPathPatch.read(existing, assertion.getKey()),
                    patch, assertion.getKey(), assertion.getValue())) {
                continue;
            }
            throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, assertion.getKey());
        }
        CanvasEdge patched = existing;
        for (String path : patch.keySet().stream().sorted().toList()) {
            patched = LeafPathPatch.write(patched, path, patch.get(path));
        }
        edges.set(edges.indexOf(existing), patched);
    }

    private static void removeConnection(Operation operation, List<CanvasEdge> edges) {
        CanvasEdge existing = requireEdge(operation, edges);
        Object expected = operation.params().get("expected");
        if (expected != null) {
            Validate.isTrue(expected instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
            verifyBaseline(existing, (Map<?, ?>) expected);
        }
        edges.remove(existing);
    }

    private static void verifyBaseline(CanvasEdge edge, Map<?, ?> baseline) {
        Validate.isTrue(!baseline.isEmpty(), CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
        for (Map.Entry<?, ?> entry : baseline.entrySet()) {
            Validate.isTrue(entry.getKey() instanceof String,
                    CanvasErrorCode.INVALID_OPERATION_BATCH, "expected");
            String path = (String) entry.getKey();
            if (!LeafPathPatch.matches(LeafPathPatch.read(edge, path), entry.getValue())) {
                throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, path);
            }
        }
    }

    private static CanvasNode requireElement(Operation operation, List<CanvasNode> nodes) {
        Id elementId = operation.target().elementId();
        Validate.isTrue(elementId != null, CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId");
        return findNode(nodes, elementId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId"));
    }

    private static CanvasEdge requireEdge(Operation operation, List<CanvasEdge> edges) {
        Id elementId = operation.target().elementId();
        Validate.isTrue(elementId != null, CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId");
        return findEdge(edges, elementId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.PRECONDITION_FAILED, "elementId"));
    }

    private static Optional<CanvasNode> findNode(List<CanvasNode> nodes, Id elementId) {
        return nodes.stream().filter(node -> node.id().equals(elementId)).findFirst();
    }

    private static Optional<CanvasEdge> findEdge(List<CanvasEdge> edges, Id elementId) {
        return edges.stream().filter(edge -> edge.id().equals(elementId)).findFirst();
    }

    private static double numberParam(Map<String, Object> params, String key, double fallback) {
        Object value = params.get(key);
        if (value == null) {
            return fallback;
        }
        Validate.isTrue(value instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, key);
        return ((Number) value).doubleValue();
    }
}
