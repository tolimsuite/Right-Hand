package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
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

final class TaskRequestHash {

    private static final char FIELD_SEPARATOR = '|';

    private TaskRequestHash() {
    }

    static String of(Task task) {
        Validate.notNull(task, "task");
        String canonical = task.taskId().value() + FIELD_SEPARATOR + task.canvasId().value() + FIELD_SEPARATOR
                + task.prompt() + FIELD_SEPARATOR + canonicalValue(task.options());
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
