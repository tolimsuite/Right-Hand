// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class OperationApplicationService implements CanvasOperationApplier {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> PATCH_PARAMS = Set.of("patch", "before");

    private final CanvasRepository canvasRepository;
    private final OperationLogRepository operationLogRepository;
    private final CanvasSnapshotRepository snapshotRepository;
    private final SnapshotCadence snapshotCadence;
    private final SnapshotHasher snapshotHasher = new SnapshotHasher();

    public OperationApplicationService(CanvasRepository canvasRepository,
                                       OperationLogRepository operationLogRepository,
                                       CanvasSnapshotRepository snapshotRepository) {
        this(canvasRepository, operationLogRepository, snapshotRepository, SnapshotCadence.DEFAULT_INTERVAL);
    }

    OperationApplicationService(CanvasRepository canvasRepository,
                                OperationLogRepository operationLogRepository,
                                CanvasSnapshotRepository snapshotRepository,
                                Duration snapshotInterval) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.operationLogRepository = Validate.notNull(operationLogRepository, "operationLogRepository");
        this.snapshotRepository = Validate.notNull(snapshotRepository, "snapshotRepository");
        this.snapshotCadence = new SnapshotCadence(snapshotInterval);
    }

    @Override
    public void apply(List<Operation> operations) {
        requireUniformBatch(operations);
        Id canvasId = operations.getFirst().target().canvasId();
        if (isFullyReplayed(canvasId, operations)) {
            return;
        }
        Canvas canvas = canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
        long operationVersion = operations.getFirst().canvasVersion();
        if (canvas.version() != operationVersion) {
            throw new BizException(CanvasErrorCode.VERSION_CONFLICT, operationVersion, canvas.version());
        }
        for (Operation operation : operations) {
            verifyPreconditions(operation, canvas);
        }
        List<CanvasNode> nodes = new ArrayList<>(canvas.nodes());
        List<CanvasEdge> edges = new ArrayList<>(canvas.edges());
        for (Operation operation : operations) {
            applyOperation(operation, nodes, edges);
        }
        Canvas updated = new Canvas(canvasId, canvas.version() + 1, nodes, edges);
        snapshotIfStale(canvas, updated);
        canvasRepository.save(updated, canvas.version());
        for (Operation operation : operations) {
            operationLogRepository.markApplied(canvasId, operation.idempotencyKey(), operation.operationId());
        }
    }

    private static void requireUniformBatch(List<Operation> operations) {
        Validate.isTrue(operations != null && !operations.isEmpty(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "operations");
        Operation first = operations.getFirst();
        for (Operation operation : operations) {
            Validate.isTrue(operation.target().canvasId().equals(first.target().canvasId()),
                    CanvasErrorCode.INVALID_OPERATION_BATCH, "canvasId");
            Validate.isTrue(operation.canvasVersion() == first.canvasVersion(),
                    CanvasErrorCode.INVALID_OPERATION_BATCH, "canvasVersion");
        }
    }

    private boolean isFullyReplayed(Id canvasId, List<Operation> operations) {
        List<Operation> pending = operations.stream()
                .filter(operation -> !operationLogRepository.isApplied(canvasId, operation.idempotencyKey()))
                .toList();
        Validate.isTrue(pending.isEmpty() || pending.size() == operations.size(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "idempotencyKey");
        return pending.isEmpty();
    }

    private void verifyPreconditions(Operation operation, Canvas canvas) {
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
        CanvasNode node = requireTargetNode(operation, canvas.nodes());
        for (FieldPrecondition field : preconditions.fields()) {
            if (!satisfies(node, field)) {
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

    private static void applyOperation(Operation operation, List<CanvasNode> nodes, List<CanvasEdge> edges) {
        switch (operation.type()) {
            case "element.add" -> addElement(operation, nodes);
            case "element.update" -> updateElement(operation, nodes);
            case "element.move" -> moveElement(operation, nodes);
            case "element.remove" -> removeElement(operation, nodes, edges);
            default -> throw new BizException(CanvasErrorCode.UNKNOWN_OPERATION_TYPE, operation.type());
        }
    }

    private static void addElement(Operation operation, List<CanvasNode> nodes) {
        Object payload = operation.params().get("node");
        Validate.isTrue(payload instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, "node");
        CanvasNode node;
        try {
            node = MAPPER.convertValue(payload, CanvasNode.class);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, exception, "node");
        }
        Optional<CanvasNode> existing = findNode(nodes, node.id());
        if (existing.isEmpty()) {
            nodes.add(node);
            return;
        }
        Validate.isTrue(sameContent(existing.get(), node), CanvasErrorCode.PRECONDITION_FAILED, "node");
    }

    private static boolean sameContent(CanvasNode left, CanvasNode right) {
        return left.type().equals(right.type())
                && Double.compare(left.x(), right.x()) == 0
                && Double.compare(left.y(), right.y()) == 0
                && Double.compare(left.width(), right.width()) == 0
                && Double.compare(left.height(), right.height()) == 0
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
        Map<String, Object> params = operation.params();
        Validate.isTrue(params.keySet().equals(PATCH_PARAMS),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "params");
        Map<String, Object> patch = mapParam(params, "patch");
        Map<String, Object> before = mapParam(params, "before");
        Validate.isTrue(!patch.isEmpty() && !before.isEmpty(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "patch");
        for (Map.Entry<String, Object> assertion : before.entrySet()) {
            Validate.isTrue(!"id".equals(assertion.getKey()),
                    CanvasErrorCode.INVALID_OPERATION_BATCH, assertion.getKey());
            Optional<Object> actual = LeafPathPatch.read(existing, assertion.getKey());
            if (LeafPathPatch.matches(actual, assertion.getValue())) {
                continue;
            }
            if (patch.containsKey(assertion.getKey())
                    && LeafPathPatch.matches(actual, patch.get(assertion.getKey()))) {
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

    private static CanvasNode requireElement(Operation operation, List<CanvasNode> nodes) {
        Id elementId = operation.target().elementId();
        Validate.isTrue(elementId != null, CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId");
        return findNode(nodes, elementId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, "elementId"));
    }

    private static Optional<CanvasNode> findNode(List<CanvasNode> nodes, Id elementId) {
        return nodes.stream().filter(node -> node.id().equals(elementId)).findFirst();
    }

    private static double numberParam(Map<String, Object> params, String key, double fallback) {
        Object value = params.get(key);
        if (value == null) {
            return fallback;
        }
        Validate.isTrue(value instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, key);
        return ((Number) value).doubleValue();
    }

    private void snapshotIfStale(Canvas canvas, Canvas updated) {
        Instant now = Instant.now();
        boolean contentChanged = !snapshotHasher.hash(canvas).equals(snapshotHasher.hash(updated));
        Optional<Canvas> latestSnapshot = snapshotRepository.recent(canvas.id(), 1).stream().findFirst();
        Optional<Instant> latestTakenAt = snapshotRepository.latestTakenAt(canvas.id());
        if (snapshotCadence.shouldCapture(contentChanged, canvas.version(), latestSnapshot, latestTakenAt, now)) {
            snapshotRepository.save(canvas, now);
        }
    }
}
