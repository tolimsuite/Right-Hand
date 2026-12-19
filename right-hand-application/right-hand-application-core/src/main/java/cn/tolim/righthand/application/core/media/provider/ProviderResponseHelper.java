package cn.tolim.righthand.application.core.media.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Iterator;
import org.apache.commons.lang3.StringUtils;

public final class ProviderResponseHelper {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ProviderResponseHelper() {}

    public static JsonNode readTree(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        try {
            return MAPPER.readTree(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String readText(JsonNode root, String... paths) {
        if (root == null || paths == null) {
            return null;
        }
        for (String path : paths) {
            JsonNode hit = nodeByPath(root, path);
            if (hit != null && !hit.isNull()) {
                String value = hit.asText();
                if (StringUtils.isNotBlank(value)) {
                    return value;
                }
            }
        }
        return null;
    }

    public static JsonNode nodeByPath(JsonNode root, String dotPath) {
        if (root == null || StringUtils.isBlank(dotPath)) {
            return null;
        }
        String[] parts = dotPath.split("\\.");
        JsonNode current = root;
        for (String part : parts) {
            if (current == null) {
                return null;
            }
            if (isNumber(part) && current.isArray()) {
                int index = Integer.parseInt(part);
                if (index >= current.size()) {
                    return null;
                }
                current = current.get(index);
                continue;
            }
            current = current.get(part);
        }
        return current;
    }

    public static Integer readInt(JsonNode root, String... paths) {
        if (root == null || paths == null) {
            return null;
        }
        for (String path : paths) {
            JsonNode hit = nodeByPath(root, path);
            if (hit != null && !hit.isNull() && hit.isNumber()) {
                if (hit.isFloatingPointNumber()) {
                    return (int) Math.ceil(hit.doubleValue());
                }
                return hit.intValue();
            }
        }
        return null;
    }

    public static String findFirstUrl(JsonNode root) {
        if (root == null) {
            return null;
        }
        if (root.isTextual() && root.asText().startsWith("http")) {
            return root.asText();
        }
        if (root.isObject()) {
            JsonNode direct = root.get("url");
            if (direct != null && direct.isTextual() && direct.asText().startsWith("http")) {
                return direct.asText();
            }
            Iterator<JsonNode> elements = root.elements();
            while (elements.hasNext()) {
                String candidate = findFirstUrl(elements.next());
                if (candidate != null) {
                    return candidate;
                }
            }
        } else if (root.isArray()) {
            for (JsonNode node : root) {
                String candidate = findFirstUrl(node);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static boolean isNumber(String value) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        for (char c : value.toCharArray()) {
            if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }
}
