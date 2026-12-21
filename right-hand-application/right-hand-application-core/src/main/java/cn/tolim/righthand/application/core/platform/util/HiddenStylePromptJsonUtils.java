package cn.tolim.righthand.application.core.platform.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class HiddenStylePromptJsonUtils {
    public static final String KEY_CHARACTER = "character";

    public static final String KEY_SCENE = "scene";

    public static final String KEY_PROP = "prop";

    private static final Set<String> ALLOWED_KEYS = Set.of(KEY_CHARACTER, KEY_SCENE, KEY_PROP);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private HiddenStylePromptJsonUtils() {}

    public static String normalize(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(json);
            if (Objects.isNull(root) || !root.isObject()) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.platform.util.hidden_style_prompt_json_utils.1"));
            }
            root.fieldNames().forEachRemaining(key -> {
                if (!ALLOWED_KEYS.contains(key)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.application_core.platform.util.hidden_style_prompt_json_utils.2"));
                }
            });
            Map<String, String> normalized = new LinkedHashMap<>();
            normalized.put(KEY_CHARACTER, readTextValue(root, KEY_CHARACTER));
            normalized.put(KEY_SCENE, readTextValue(root, KEY_SCENE));
            normalized.put(KEY_PROP, readTextValue(root, KEY_PROP));
            return OBJECT_MAPPER.writeValueAsString(normalized);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.6"),
                    e);
        }
    }

    public static String fromCharacterPrompt(String promptText) {
        return withCharacterPrompt(null, promptText);
    }

    public static String withCharacterPrompt(String json, String promptText) {
        String scenePrompt = "";
        String propPrompt = "";
        if (StrUtil.isNotBlank(json)) {
            String normalized = normalize(json);
            try {
                JsonNode root = OBJECT_MAPPER.readTree(normalized);
                scenePrompt = readTextValue(root, KEY_SCENE);
                propPrompt = readTextValue(root, KEY_PROP);
            } catch (Exception e) {
                throw new IllegalArgumentException(
                        Messages.get(
                                "error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.6"),
                        e);
            }
        }
        Map<String, String> promptMap = new LinkedHashMap<>();
        promptMap.put(KEY_CHARACTER, StrUtil.nullToEmpty(promptText));
        promptMap.put(KEY_SCENE, scenePrompt);
        promptMap.put(KEY_PROP, propPrompt);
        try {
            return OBJECT_MAPPER.writeValueAsString(promptMap);
        } catch (Exception e) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.platform.util.hidden_style_prompt_json_utils.3"), e);
        }
    }

    public static String resolve(String json, String key, String fallback) {
        if (StrUtil.isBlank(json) || !ALLOWED_KEYS.contains(key)) {
            return StrUtil.nullToEmpty(fallback);
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(json);
            if (Objects.isNull(root) || !root.isObject()) {
                return StrUtil.nullToEmpty(fallback);
            }
            JsonNode value = root.get(key);
            if (Objects.isNull(value) || !value.isTextual() || StrUtil.isBlank(value.asText())) {
                return StrUtil.nullToEmpty(fallback);
            }
            return value.asText();
        } catch (Exception e) {
            return StrUtil.nullToEmpty(fallback);
        }
    }

    private static String readTextValue(JsonNode root, String key) {
        JsonNode value = root.get(key);
        if (Objects.isNull(value) || value.isNull()) {
            return "";
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.platform.util.hidden_style_prompt_json_utils.4"));
        }
        return value.asText();
    }
}
