// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.Operation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

final class CanvasDocumentPatch {

    private static final String TITLE = "title";
    private static final String VIEWPORT = "viewport";
    private static final Set<String> VIEWPORT_KEYS = Set.of("x", "y", "zoom");
    private static final Set<String> PATCH_PARAMS = Set.of("patch", "before");

    private CanvasDocumentPatch() {
    }

    static CanvasDocument apply(Operation operation, CanvasDocument document) {
        Map<String, Object> patch = patchParam(operation);
        Map<String, Object> before = baselineParam(operation);
        for (Map.Entry<String, Object> assertion : before.entrySet()) {
            requireReadablePath(assertion.getKey());
            Optional<Object> actual = read(document, assertion.getKey());
            boolean satisfied = LeafPathPatch.matches(actual, assertion.getValue())
                    || (patch.containsKey(assertion.getKey())
                    && LeafPathPatch.matches(actual, patch.get(assertion.getKey())));
            if (!satisfied) {
                throw new BizException(CanvasErrorCode.PRECONDITION_FAILED, assertion.getKey());
            }
        }
        CanvasDocument patched = document;
        for (String path : patch.keySet().stream().sorted().toList()) {
            patched = write(patched, path, patch.get(path));
        }
        return patched;
    }

    static void requireShape(Operation operation) {
        patchParam(operation);
        baselineParam(operation).keySet().forEach(CanvasDocumentPatch::requireReadablePath);
        requirePatchPaths(operation);
    }

    private static void requirePatchPaths(Operation operation) {
        for (Map.Entry<String, Object> entry : mapParam(operation.params(), "patch").entrySet()) {
            write(CanvasDocument.empty(), entry.getKey(), entry.getValue());
        }
    }

    static Optional<Object> read(CanvasDocument document, String path) {
        String[] segments = split(path);
        if (TITLE.equals(segments[0])) {
            Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
            return Optional.ofNullable(document.title());
        }
        requireViewportRoot(segments, path);
        if (segments.length == 1) {
            return Optional.of(document.viewport());
        }
        return Optional.ofNullable(document.viewport().get(segments[1]));
    }

    static CanvasDocument write(CanvasDocument document, String path, Object value) {
        String[] segments = split(path);
        if (TITLE.equals(segments[0])) {
            Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
            return new CanvasDocument(titleValue(value, path), document.viewport());
        }
        requireViewportRoot(segments, path);
        Validate.isTrue(segments.length == 2, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        Validate.isTrue(VIEWPORT_KEYS.contains(segments[1]), CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        Map<String, Object> viewport = new LinkedHashMap<>(document.viewport());
        viewport.put(segments[1], viewportValue(value, path));
        return new CanvasDocument(document.title(), viewport);
    }

    private static void requireReadablePath(String path) {
        String[] segments = split(path);
        if (TITLE.equals(segments[0])) {
            Validate.isTrue(segments.length == 1, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
            return;
        }
        requireViewportRoot(segments, path);
        Validate.isTrue(segments.length <= 2, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        if (segments.length == 2) {
            Validate.isTrue(VIEWPORT_KEYS.contains(segments[1]), CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        }
    }

    private static void requireViewportRoot(String[] segments, String path) {
        Validate.isTrue(VIEWPORT.equals(segments[0]), CanvasErrorCode.INVALID_OPERATION_BATCH, path);
    }

    private static String titleValue(Object value, String path) {
        if (value == null) {
            return null;
        }
        Validate.isTrue(value instanceof String, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return (String) value;
    }

    private static Object viewportValue(Object value, String path) {
        Validate.isTrue(value instanceof Number, CanvasErrorCode.INVALID_OPERATION_BATCH, path);
        return value;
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

    private static Map<String, Object> mapParam(Map<String, Object> params, String key) {
        Object value = params.get(key);
        Validate.isTrue(value instanceof Map, CanvasErrorCode.INVALID_OPERATION_BATCH, key);
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) value;
        return map;
    }

    private static String[] split(String path) {
        return LeafPathPatch.split(path);
    }
}
