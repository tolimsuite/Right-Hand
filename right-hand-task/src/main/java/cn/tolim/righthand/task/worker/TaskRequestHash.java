package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class TaskRequestHash {

    private static final char FIELD_SEPARATOR = '|';

    private TaskRequestHash() {
    }

    public static String of(Task task) {
        return of(task.canvasId(), task.canvasVersion(), task.prompt(), task.providerId(), task.modelId(),
                task.options());
    }

    public static String of(Id canvasId, long canvasVersion, String prompt, String providerId, String modelId,
                            Map<String, Object> options) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(canvasVersion, "canvasVersion", 0, Long.MAX_VALUE);
        Validate.notBlank(prompt, "prompt");
        // The task identity is deliberately absent: an identical request must hash equally across submissions.
        String canonical = canvasId.value() + FIELD_SEPARATOR + canvasVersion + FIELD_SEPARATOR + prompt
                + FIELD_SEPARATOR + (providerId == null ? "" : providerId) + FIELD_SEPARATOR
                + (modelId == null ? "" : modelId) + FIELD_SEPARATOR + canonicalValue(options);
        return sha256(canonical);
    }

    private static String canonicalValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map<?, ?> map) {
            // Sorted keys keep the hash independent of the map implementation a caller happens to send.
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((key, entry) -> sorted.put(String.valueOf(key), entry));
            List<String> entries = new ArrayList<>(sorted.size());
            sorted.forEach((key, entry) -> entries.add(key + '=' + canonicalValue(entry)));
            return "{" + String.join(",", entries) + "}";
        }
        if (value instanceof Collection<?> collection) {
            List<String> entries = new ArrayList<>(collection.size());
            collection.forEach(entry -> entries.add(canonicalValue(entry)));
            return "[" + String.join(",", entries) + "]";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return '"' + String.valueOf(value) + '"';
    }

    private static String sha256(String canonical) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
