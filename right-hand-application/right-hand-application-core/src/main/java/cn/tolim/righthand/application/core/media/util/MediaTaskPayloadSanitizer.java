package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class MediaTaskPayloadSanitizer {

    private static final int BINARY_TEXT_MIN_LENGTH = 1024;

    private static final int BINARY_FIELD_MIN_LENGTH = 128;

    private static final String BINARY_OMITTED = "[内嵌文件已移除]";

    private static final Set<String> BINARY_FIELD_NAMES = Set.of(
            "base64",
            "b64json",
            "imagebase64",
            "audiobase64",
            "videobase64",
            "filebase64",
            "filecontent",
            "imagedata",
            "audiodata",
            "videodata",
            "inlinedata",
            "bytes");

    private static final Set<String> FAN_IN_CONTEXT_KEYS = Set.of("sbzImageGenCtx", "sbzVideoGenCtx");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    public static final String DELIVERY_AUTHORIZED_IMAGES = "deliveryAuthorizedReferenceImages";
    public static final String MANAGED_REFERENCE_IMAGES = "managedReferenceImages";
    public static final String STORED_REFERENCE_IMAGES = "storedReferenceImages";

    private MediaTaskPayloadSanitizer() {}

    public static String serializeRequest(Object request) {
        String json;
        if (request instanceof cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest image) {
            cn.hutool.json.JSONObject payload = JSONUtil.parseObj(image);
            payload.remove(MANAGED_REFERENCE_IMAGES);
            payload.remove(DELIVERY_AUTHORIZED_IMAGES);
            payload.remove(STORED_REFERENCE_IMAGES);
            if (image.getManagedReferenceImages() != null
                    && !image.getManagedReferenceImages().isEmpty())
                payload.set(MANAGED_REFERENCE_IMAGES, image.getManagedReferenceImages());
            if (image.getDeliveryAuthorizedReferenceImages() != null
                    && !image.getDeliveryAuthorizedReferenceImages().isEmpty())
                payload.set(DELIVERY_AUTHORIZED_IMAGES, image.getDeliveryAuthorizedReferenceImages());
            if (image.getStoredReferenceImages() != null
                    && !image.getStoredReferenceImages().isEmpty())
                payload.set(STORED_REFERENCE_IMAGES, image.getStoredReferenceImages());
            json = payload.toString();
        } else if (request instanceof cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest) {
            cn.hutool.json.JSONObject payload = JSONUtil.parseObj(request);
            payload.remove("resolvedReferenceVideos");
            json = payload.toString();
        } else {
            json = JSONUtil.toJsonStr(request);
        }
        if (request instanceof cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest) {
            json = cn.tolim.righthand.application.core.media.provider.ReasoningContentSanitizer.sanitizeJson(json);
        }
        if (containsEmbeddedBinary(json)) {
            log.error(Messages.get(
                    "log.application_core.media.util.media_task_payload_sanitizer.1", StrUtil.length(json)));
            throw new ServiceException(
                    Messages.get("error.application_core.media.util.media_task_payload_sanitizer.1"));
        }
        return json;
    }

    public static String sanitizeForStorage(String payload) {
        if (StrUtil.isBlank(payload)) {
            return payload;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(payload);
            if (root == null) {
                return payload;
            }
            if (root.isTextual() && looksLikeEmbeddedBinary(root.asText(), null)) {
                log.error(Messages.get(
                        "log.application_core.media.util.media_task_payload_sanitizer.2", payload.length()));
                return BINARY_OMITTED;
            }
            boolean changed = sanitizeNode(root, null);
            return changed ? OBJECT_MAPPER.writeValueAsString(root) : payload;
        } catch (Exception parseException) {
            if (looksLikeEmbeddedBinary(payload, null)) {
                log.error(Messages.get(
                        "log.application_core.media.util.media_task_payload_sanitizer.3", payload.length()));
                return BINARY_OMITTED;
            }
            return payload;
        }
    }

    public static String compactTerminalRequest(String mediaType, String status, String requestJson) {
        return compactTerminalRequest(mediaType, status, requestJson, false);
    }

    public static String compactTerminalRequest(
            String mediaType, String status, String requestJson, boolean retainVideoRegenerationPrompt) {
        boolean terminal = Objects.equals(status, MediaTaskStatus.SUCCEEDED.name())
                || Objects.equals(status, MediaTaskStatus.FAILED.name())
                || Objects.equals(status, MediaTaskStatus.CANCELLED.name());
        if (!terminal || StrUtil.isBlank(requestJson)) {
            return requestJson;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(requestJson);
            if (!(root instanceof ObjectNode objectNode)) {
                log.error(Messages.get("log.application_core.media.util.media_task_payload_sanitizer.4"));
                return compactFallback();
            }
            if (objectNode.path("payloadCompacted").asBoolean(false)) {
                return requestJson;
            }
            if (Objects.equals(mediaType, MediaType.TEXT.name())) {
                JsonNode messages = objectNode.get("messages");
                int messageCount = messages instanceof ArrayNode ? messages.size() : 0;
                objectNode.remove("messages");
                objectNode.put("messageCount", messageCount);
            }
            if (Objects.equals(mediaType, MediaType.TEXT.name())
                    || Objects.equals(mediaType, MediaType.IMAGE.name())
                    || Objects.equals(mediaType, MediaType.VIDEO.name())) {
                JsonNode options = objectNode.path("options");
                boolean keepH3Prompt = retainVideoRegenerationPrompt
                        && MediaType.VIDEO.name().equals(mediaType)
                        && MediaTaskStatus.SUCCEEDED.name().equals(status)
                        && "768P"
                                .equalsIgnoreCase(options.path("resolution")
                                        .asText(options.path("size").asText("768P")));
                if (!keepH3Prompt) {
                    objectNode.remove("prompt");
                }
                objectNode.remove("taskPromptDigest");
                if (options instanceof ObjectNode optionObject) {
                    optionObject.remove("referenceManifest");
                }
            }
            if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
                boolean keepVoiceSample =
                        "operator_voice".equals(objectNode.path("bizTaskType").asText())
                                && objectNode.path("userId").asLong() < 0
                                && !objectNode
                                        .path("options")
                                        .path("optimizeTextPreview")
                                        .asBoolean(false)
                                && objectNode.path("ttsText").isTextual()
                                && objectNode.path("ttsText").asText().length() <= 500;
                if (!keepVoiceSample) objectNode.remove("ttsText");
            }
            objectNode.put("payloadCompacted", true);
            return OBJECT_MAPPER.writeValueAsString(objectNode);
        } catch (Exception exception) {
            log.error(Messages.get(
                    "log.application_core.media.util.media_task_payload_sanitizer.5", exception.getMessage()));
            return compactFallback();
        }
    }

    public static String compactTerminalTextRequest(String mediaType, String status, String requestJson) {
        return compactTerminalRequest(mediaType, status, requestJson);
    }

    public static boolean isPayloadCompacted(String requestJson) {
        if (StrUtil.isBlank(requestJson)) {
            return false;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(requestJson);
            return root != null && root.path("payloadCompacted").asBoolean(false);
        } catch (Exception exception) {
            return false;
        }
    }

    public static String removeConsumedFanInContext(String requestJson, String contextKey) {
        if (StrUtil.isBlank(requestJson) || !FAN_IN_CONTEXT_KEYS.contains(contextKey)) {
            return requestJson;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(requestJson);
            if (!(root instanceof ObjectNode objectNode)) {
                return requestJson;
            }
            JsonNode options = objectNode.get("options");
            if (!(options instanceof ObjectNode optionObject) || !optionObject.has(contextKey)) {
                return requestJson;
            }
            optionObject.remove(contextKey);
            return OBJECT_MAPPER.writeValueAsString(objectNode);
        } catch (Exception exception) {
            log.error(Messages.get(
                    "log.application_core.media.util.media_task_payload_sanitizer.6",
                    contextKey,
                    exception.getMessage()));
            return requestJson;
        }
    }

    private static boolean containsEmbeddedBinary(String payload) {
        if (StrUtil.isBlank(payload)) {
            return false;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(payload);
            return root != null && containsEmbeddedBinary(root, null);
        } catch (Exception ignored) {
            return looksLikeEmbeddedBinary(payload, null);
        }
    }

    private static boolean containsEmbeddedBinary(JsonNode node, String fieldName) {
        if (node == null || node.isNull()) {
            return false;
        }
        if (node.isTextual()) {
            return looksLikeEmbeddedBinary(node.asText(), fieldName);
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (containsEmbeddedBinary(field.getValue(), field.getKey())) {
                    return true;
                }
            }
            return false;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                if (containsEmbeddedBinary(child, fieldName)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean sanitizeNode(JsonNode node, String fieldName) {
        if (node == null || node.isNull()) {
            return false;
        }
        boolean changed = false;
        if (node.isObject()) {
            ObjectNode objectNode = (ObjectNode) node;
            Iterator<Map.Entry<String, JsonNode>> fields = objectNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                JsonNode value = field.getValue();
                if (value != null && value.isTextual() && looksLikeEmbeddedBinary(value.asText(), field.getKey())) {
                    objectNode.put(field.getKey(), BINARY_OMITTED);
                    changed = true;
                    continue;
                }
                changed = sanitizeNode(value, field.getKey()) || changed;
            }
            return changed;
        }
        if (node.isArray()) {
            ArrayNode arrayNode = (ArrayNode) node;
            for (int index = 0; index < arrayNode.size(); index++) {
                JsonNode child = arrayNode.get(index);
                if (child != null && child.isTextual() && looksLikeEmbeddedBinary(child.asText(), fieldName)) {
                    arrayNode.set(index, OBJECT_MAPPER.getNodeFactory().textNode(BINARY_OMITTED));
                    changed = true;
                    continue;
                }
                changed = sanitizeNode(child, fieldName) || changed;
            }
        }
        return changed;
    }

    private static boolean looksLikeEmbeddedBinary(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            return false;
        }
        String compact = value.trim();
        String lower = compact.toLowerCase(Locale.ROOT);
        int dataUriStart = lower.indexOf("data:");
        int dataUriPayload = lower.indexOf(";base64,", Math.max(dataUriStart, 0));
        if (dataUriStart >= 0 && dataUriPayload > dataUriStart) {
            return true;
        }
        int threshold = isBinaryField(fieldName) ? BINARY_FIELD_MIN_LENGTH : BINARY_TEXT_MIN_LENGTH;
        if (compact.length() < threshold) {
            return false;
        }
        return looksLikeBase64(compact) || looksLikeHexBinary(compact) || containsEncodedToken(compact, threshold);
    }

    private static boolean isBinaryField(String fieldName) {
        if (StrUtil.isBlank(fieldName)) {
            return false;
        }
        String normalized = fieldName.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
        return BINARY_FIELD_NAMES.contains(normalized);
    }

    private static boolean looksLikeBase64(String value) {
        int encodedChars = 0;
        int paddingChars = 0;
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (Character.isWhitespace(current)) {
                continue;
            }
            boolean encoded = current >= 'A' && current <= 'Z'
                    || current >= 'a' && current <= 'z'
                    || current >= '0' && current <= '9'
                    || current == '+'
                    || current == '/'
                    || current == '-'
                    || current == '_';
            if (encoded) {
                encodedChars++;
                continue;
            }
            if (current == '=') {
                paddingChars++;
                continue;
            }
            return false;
        }
        return encodedChars >= BINARY_TEXT_MIN_LENGTH || encodedChars >= BINARY_FIELD_MIN_LENGTH && paddingChars <= 2;
    }

    private static boolean looksLikeHexBinary(String value) {
        if (value.length() < BINARY_TEXT_MIN_LENGTH * 2 || value.length() % 2 != 0) {
            return false;
        }
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            boolean hex = current >= '0' && current <= '9'
                    || current >= 'a' && current <= 'f'
                    || current >= 'A' && current <= 'F';
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsEncodedToken(String value, int threshold) {
        int base64Run = 0;
        int hexRun = 0;
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            boolean base64 = current >= 'A' && current <= 'Z'
                    || current >= 'a' && current <= 'z'
                    || current >= '0' && current <= '9'
                    || current == '+'
                    || current == '/'
                    || current == '-'
                    || current == '_'
                    || current == '=';
            base64Run = base64 ? base64Run + 1 : 0;
            if (base64Run >= threshold) {
                return true;
            }

            boolean hex = current >= '0' && current <= '9'
                    || current >= 'a' && current <= 'f'
                    || current >= 'A' && current <= 'F';
            hexRun = hex ? hexRun + 1 : 0;
            if (hexRun >= BINARY_TEXT_MIN_LENGTH * 2) {
                return true;
            }
        }
        return false;
    }

    private static String compactFallback() {
        ObjectNode fallback = OBJECT_MAPPER.createObjectNode();
        fallback.put("messageCount", 0);
        fallback.put("payloadCompacted", true);
        return fallback.toString();
    }
}
