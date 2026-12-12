// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

final class LeafPathPatch {

    private static final Set<String> EDGE_IMMUTABLE_ROOTS = Set.of("id", "sourceNodeId", "targetNodeId");

    private LeafPathPatch() {
    }

    static Optional<Object> read(CanvasNode node, String path) {
        String[] segments = split(path);
        if ("id".equals(segments[0])) {
            Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
            return Optional.of(node.id().value());
        }
        if ("data".equals(segments[0])) {
            return segments.length == 1 ? Optional.of(node.data()) : readData(node.data(), segments);
        }
        Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        Object value = switch (segments[0]) {
            case "type" -> node.type();
            case "x" -> node.x();
            case "y" -> node.y();
            case "width" -> node.width();
            case "height" -> node.height();
            default -> throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        };
        return Optional.of(value);
    }

    static boolean matches(Optional<Object> actual, Object expected) {
        if (expected == null) {
            return actual.isEmpty();
        }
        return actual.isPresent() && jsonEquals(actual.get(), expected);
    }

    static boolean jsonEquals(Object left, Object right) {
        if (left instanceof Number leftNumber && right instanceof Number rightNumber) {
            return Double.compare(leftNumber.doubleValue(), rightNumber.doubleValue()) == 0;
        }
        if (left instanceof Map<?, ?> leftMap && right instanceof Map<?, ?> rightMap) {
            if (leftMap.size() != rightMap.size()) {
                return false;
            }
            for (Map.Entry<?, ?> entry : leftMap.entrySet()) {
                if (!rightMap.containsKey(entry.getKey())
                        || !jsonEquals(entry.getValue(), rightMap.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (left instanceof List<?> leftList && right instanceof List<?> rightList) {
            if (leftList.size() != rightList.size()) {
                return false;
            }
            for (int index = 0; index < leftList.size(); index++) {
                if (!jsonEquals(leftList.get(index), rightList.get(index))) {
                    return false;
                }
            }
            return true;
        }
        return Objects.equals(left, right);
    }

    static CanvasNode write(CanvasNode node, String path, Object value) {
        String[] segments = split(path);
        Validate.isTrue(!"id".equals(segments[0]), CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        if ("data".equals(segments[0])) {
            Map<String, Object> data = segments.length == 1
                    ? replaceData(value, path)
                    : putPath(node.data(), segments, 1, value);
            return new CanvasNode(node.id(), node.type(), node.x(), node.y(),
                    node.width(), node.height(), data);
        }
        Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return switch (segments[0]) {
            case "type" -> new CanvasNode(node.id(), typeValue(value, path), node.x(), node.y(),
                    node.width(), node.height(), node.data());
            case "x" -> new CanvasNode(node.id(), node.type(), numberValue(value, path), node.y(),
                    node.width(), node.height(), node.data());
            case "y" -> new CanvasNode(node.id(), node.type(), node.x(), numberValue(value, path),
                    node.width(), node.height(), node.data());
            case "width" -> new CanvasNode(node.id(), node.type(), node.x(), node.y(),
                    numberValue(value, path), node.height(), node.data());
            case "height" -> new CanvasNode(node.id(), node.type(), node.x(), node.y(),
                    node.width(), numberValue(value, path), node.data());
            default -> throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        };
    }

    static Optional<Object> read(CanvasEdge edge, String path) {
        String[] segments = split(path);
        String root = segments[0];
        if ("id".equals(root) || "sourceNodeId".equals(root) || "targetNodeId".equals(root)) {
            Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
            Object value = switch (root) {
                case "id" -> edge.id().value();
                case "sourceNodeId" -> edge.sourceNodeId().value();
                default -> edge.targetNodeId().value();
            };
            return Optional.of(value);
        }
        if ("data".equals(root)) {
            return segments.length == 1 ? Optional.of(edge.data()) : readData(edge.data(), segments);
        }
        Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        if ("type".equals(root)) {
            return Optional.of(edge.type());
        }
        throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, path);
    }

    static void requireWritableEdgePath(String path) {
        String root = split(path)[0];
        Validate.isTrue(!EDGE_IMMUTABLE_ROOTS.contains(root),
                CanvasErrorCode.INVALID_OPERATION_BATCH, path);
    }

    static CanvasEdge write(CanvasEdge edge, String path, Object value) {
        requireWritableEdgePath(path);
        String[] segments = split(path);
        if ("data".equals(segments[0])) {
            Map<String, Object> data = segments.length == 1
                    ? replaceData(value, path)
                    : putPath(edge.data(), segments, 1, value);
            return new CanvasEdge(edge.id(), edge.sourceNodeId(), edge.targetNodeId(), edge.type(), data);
        }
        Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        if ("type".equals(segments[0])) {
            return new CanvasEdge(edge.id(), edge.sourceNodeId(), edge.targetNodeId(),
                    typeValue(value, path), edge.data());
        }
        throw new BizException(CanvasErrorCode.INVALID_OPERATION_BATCH, path);
    }

    private static Optional<Object> readData(Map<String, Object> data, String[] segments) {
        Object current = data;
        for (int index = 1; index < segments.length; index++) {
            if (!(current instanceof Map<?, ?> map) || !map.containsKey(segments[index])) {
                return Optional.empty();
            }
            current = map.get(segments[index]);
        }
        return Optional.ofNullable(current);
    }

    private static Map<String, Object> replaceData(Object value, String path) {
        if (value == null) {
            return Map.of();
        }
        Validate.isTrue(value instanceof Map<?, ?>, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return keyed((Map<?, ?>) value);
    }

    private static Map<String, Object> putPath(Map<String, Object> current, String[] segments,
                                               int index, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(current);
        String key = segments[index];
        if (index == segments.length - 1) {
            if (value == null) {
                copy.remove(key);
            } else {
                copy.put(key, value);
            }
            return copy;
        }
        Map<String, Object> child = copy.get(key) instanceof Map<?, ?> nested
                ? keyed(nested)
                : new LinkedHashMap<>();
        copy.put(key, putPath(child, segments, index + 1, value));
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> keyed(Map<?, ?> map) {
        return new LinkedHashMap<>((Map<String, Object>) map);
    }

    private static String typeValue(Object value, String path) {
        Validate.isTrue(value instanceof String, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return (String) value;
    }

    private static double numberValue(Object value, String path) {
        Validate.isTrue(value instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return ((Number) value).doubleValue();
    }

    static String[] split(String path) {
        Validate.isTrue(path != null && !path.isBlank(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "path");
        String[] segments = path.split("\\.", -1);
        for (String segment : segments) {
            Validate.isTrue(!segment.isBlank(), CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        }
        return segments;
    }
}
