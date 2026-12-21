package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class SceneExtractionNormalizer {
    public static final String DEFAULT_TIME_OF_DAY = "上午";

    private static final Set<String> STANDARD_TIME_OF_DAY =
            Set.of("凌晨", "早晨", "上午", "中午", "下午", "黄昏", "夜晚", "深夜", "子夜");

    private static final Set<String> LOCATION_PLACEHOLDERS = Set.of("无", "未知", "未说明", "不明确", "无明确", "空间锚点");

    private static final Set<String> TIME_PLACEHOLDERS = Set.of("无", "未知", "未说明", "不明确", "无明确", "未定", "空");

    private static final Map<String, String> TIME_ALIASES = buildTimeAliases();

    private SceneExtractionNormalizer() {}

    public static NormalizedScene normalize(JsonNode item) {
        if (!(item instanceof ObjectNode objectNode)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.rps.helper.scene_extraction_normalizer.1"));
        }

        String rawName = readText(item, "name");
        String rawSpecificLocation = readText(item, "specificLocation", "specific_location");
        String specificLocation = cleanLocation(extractLocationFromName(rawSpecificLocation));
        if (isInvalidLocation(specificLocation)) {
            specificLocation = cleanLocation(extractLocationFromName(rawName));
        }
        if (isInvalidLocation(specificLocation)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.rps.helper.scene_extraction_normalizer.2"));
        }

        ResolvedTime resolvedTime = resolveTime(item, rawName);
        String canonicalName = specificLocation + "_" + resolvedTime.timeOfDay();

        objectNode.put("name", canonicalName);
        objectNode.put("specificLocation", specificLocation);
        objectNode.put("timeOfDay", resolvedTime.timeOfDay());

        return new NormalizedScene(
                objectNode, canonicalName, specificLocation, resolvedTime.timeOfDay(), resolvedTime.defaulted());
    }

    public static boolean isStandardTimeOfDay(String value) {
        return StrUtil.isNotBlank(value) && STANDARD_TIME_OF_DAY.contains(value.trim());
    }

    private static ResolvedTime resolveTime(JsonNode item, String rawName) {
        String normalized = normalizeTime(readText(item, "timeOfDay", "time_of_day"));
        if (Objects.nonNull(normalized)) {
            return new ResolvedTime(normalized, false);
        }

        normalized = normalizeTime(extractTimeSuffix(rawName));
        if (Objects.nonNull(normalized)) {
            return new ResolvedTime(normalized, false);
        }

        normalized = inferTimeFromText(readText(item, "plotContent", "plot_content"));
        if (Objects.nonNull(normalized)) {
            return new ResolvedTime(normalized, false);
        }

        return new ResolvedTime(DEFAULT_TIME_OF_DAY, true);
    }

    private static String normalizeTime(String rawTime) {
        if (StrUtil.isBlank(rawTime)) {
            return null;
        }
        String value = rawTime.trim();
        if (TIME_PLACEHOLDERS.contains(value)) {
            return null;
        }
        if (STANDARD_TIME_OF_DAY.contains(value)) {
            return value;
        }
        return TIME_ALIASES.get(value);
    }

    private static String inferTimeFromText(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }

        int earliestIndex = Integer.MAX_VALUE;
        String matchedTime = null;
        for (Map.Entry<String, String> entry : TIME_ALIASES.entrySet()) {
            int index = text.indexOf(entry.getKey());
            if (index >= 0 && index < earliestIndex) {
                earliestIndex = index;
                matchedTime = entry.getValue();
            }
        }
        return matchedTime;
    }

    private static String extractLocationFromName(String rawName) {
        if (StrUtil.isBlank(rawName)) {
            return null;
        }
        String name = rawName.trim();
        int separator = name.lastIndexOf('_');
        if (separator < 0) {
            return name;
        }

        String suffix = name.substring(separator + 1).trim();
        if (StrUtil.isBlank(suffix) || TIME_PLACEHOLDERS.contains(suffix) || Objects.nonNull(normalizeTime(suffix))) {
            return name.substring(0, separator);
        }
        return name;
    }

    private static String extractTimeSuffix(String rawName) {
        if (StrUtil.isBlank(rawName)) {
            return null;
        }
        int separator = rawName.lastIndexOf('_');
        if (separator < 0 || separator == rawName.length() - 1) {
            return null;
        }
        return rawName.substring(separator + 1).trim();
    }

    private static String cleanLocation(String rawLocation) {
        if (StrUtil.isBlank(rawLocation)) {
            return null;
        }
        String location =
                rawLocation.trim().replace("（推断）", "").replace("(推断)", "").trim();
        if (location.startsWith("INT-") || location.startsWith("EXT-")) {
            location = location.substring(4).trim();
        }
        return StrUtil.isBlank(location) ? null : location;
    }

    private static boolean isInvalidLocation(String location) {
        return StrUtil.isBlank(location) || LOCATION_PLACEHOLDERS.contains(location.trim());
    }

    private static String readText(JsonNode item, String... keys) {
        if (Objects.isNull(item) || keys == null) {
            return null;
        }
        for (String key : keys) {
            JsonNode value = item.get(key);
            if (Objects.nonNull(value) && !value.isNull() && StrUtil.isNotBlank(value.asText())) {
                return value.asText().trim();
            }
        }
        return null;
    }

    private static Map<String, String> buildTimeAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("凌晨", "凌晨");
        aliases.put("黎明", "凌晨");
        aliases.put("破晓", "凌晨");
        aliases.put("早晨", "早晨");
        aliases.put("清晨", "早晨");
        aliases.put("上午", "上午");
        aliases.put("白天", "上午");
        aliases.put("日间", "上午");
        aliases.put("中午", "中午");
        aliases.put("正午", "中午");
        aliases.put("下午", "下午");
        aliases.put("午后", "下午");
        aliases.put("黄昏", "黄昏");
        aliases.put("傍晚", "黄昏");
        aliases.put("夜晚", "夜晚");
        aliases.put("晚上", "夜晚");
        aliases.put("夜间", "夜晚");
        aliases.put("深夜", "深夜");
        aliases.put("午夜", "子夜");
        aliases.put("子夜", "子夜");
        return Map.copyOf(aliases);
    }

    public record NormalizedScene(
            ObjectNode item, String canonicalName, String specificLocation, String timeOfDay, boolean defaulted) {}

    private record ResolvedTime(String timeOfDay, boolean defaulted) {}
}
