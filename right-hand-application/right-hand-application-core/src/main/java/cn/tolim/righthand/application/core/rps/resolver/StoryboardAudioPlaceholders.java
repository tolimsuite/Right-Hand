package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.util.StrUtil;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;

public final class StoryboardAudioPlaceholders {
    private static final Pattern AUDIO_PLACEHOLDER = Pattern.compile("@音频(\\d+)\\[([^\\]]*)]");

    private StoryboardAudioPlaceholders() {}

    public static Pattern pattern() {
        return AUDIO_PLACEHOLDER;
    }

    public static boolean contains(String text) {
        return StrUtil.isNotBlank(text) && AUDIO_PLACEHOLDER.matcher(text).find();
    }

    public static Integer firstIndex(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        Matcher matcher = AUDIO_PLACEHOLDER.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        return parseIndex(matcher.group(1));
    }

    public static String removeAll(String text) {
        return StrUtil.isBlank(text) ? text : AUDIO_PLACEHOLDER.matcher(text).replaceAll("");
    }

    public static PlaceholderResult parse(String text) {
        PlaceholderResult result = new PlaceholderResult();
        if (StrUtil.isBlank(text)) {
            return result;
        }
        Matcher matcher = AUDIO_PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            Integer index = parseIndex(matcher.group(1));
            String name = StrUtil.trimToNull(matcher.group(2));
            if (Objects.isNull(index) || StrUtil.isBlank(name)) {
                result.conflicted = true;
                continue;
            }
            String existing = result.names.putIfAbsent(index, name);
            if (StrUtil.isNotBlank(existing) && !Objects.equals(existing, name)) {
                result.conflicted = true;
            }
        }
        return result;
    }

    private static Integer parseIndex(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Getter
    public static final class PlaceholderResult {
        private final Map<Integer, String> names = new LinkedHashMap<>();

        private boolean conflicted;

        public int nextIndex() {
            return names.keySet().stream().max(Integer::compareTo).orElse(0) + 1;
        }
    }
}
