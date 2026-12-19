package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReferenceAssetSanitizer {
    private ReferenceAssetSanitizer() {}

    private static final Pattern BRACKET_PATTERN = Pattern.compile("\\[([^\\]]+)\\]");

    private static final Pattern SPLIT_PATTERN = Pattern.compile("[、，,/／;；]+");

    private static final Set<String> PLACEHOLDER_TOKENS =
            Set.of("无", "暂无", "无引用", "无引用资产", "空", "none", "null", "n/a", "na", "/", "／", "-", "—");

    private static final String REMOVAL_MARK = "\u0000";

    public static final class Result {
        private final String text;
        private final List<String> removed;

        Result(String text, List<String> removed) {
            this.text = text;
            this.removed = removed;
        }

        public String getText() {
            return text;
        }

        public List<String> getRemoved() {
            return removed;
        }

        public boolean hasRemoval() {
            return CollectionUtil.isNotEmpty(removed);
        }
    }

    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String t = StrUtil.trim(s);
        return t.replace('-', '_').replace('－', '_').replace('‐', '_').replace('–', '_');
    }

    public static Result sanitize(String refText, Collection<String> whitelistRaw) {
        if (StrUtil.isBlank(refText)) {
            return new Result(refText, Collections.emptyList());
        }
        if (CollectionUtil.isEmpty(whitelistRaw)) {
            return new Result(refText, Collections.emptyList());
        }
        Set<String> whitelist = new HashSet<>();
        for (String nm : whitelistRaw) {
            if (StrUtil.isNotBlank(nm)) {
                whitelist.add(normalize(nm));
            }
        }

        List<String> removed = new ArrayList<>();
        Matcher matcher = BRACKET_PATTERN.matcher(refText);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String inner = StrUtil.trim(matcher.group(1));
            if (shouldKeep(inner, whitelist)) {
                matcher.appendReplacement(buffer, Matcher.quoteReplacement(matcher.group()));
            } else {
                removed.add(inner);
                matcher.appendReplacement(buffer, REMOVAL_MARK);
            }
        }
        matcher.appendTail(buffer);

        String cleaned = removed.isEmpty() ? refText : cleanupMarks(buffer.toString());
        return new Result(cleaned, removed);
    }

    private static boolean shouldKeep(String inner, Set<String> whitelist) {
        if (StrUtil.isBlank(inner) || isPlaceholder(inner)) {
            return true;
        }
        if (hitsWhitelist(inner, whitelist)) {
            return true;
        }
        for (String token : SPLIT_PATTERN.split(inner)) {
            String name = StrUtil.trim(token);
            if (StrUtil.isBlank(name) || isPlaceholder(name)) {
                continue;
            }
            if (!hitsWhitelist(name, whitelist)) {
                return false;
            }
        }
        return true;
    }

    private static boolean hitsWhitelist(String name, Set<String> whitelist) {
        for (String key : StoryboardImageReferenceResolver.candidateLookupKeys(name)) {
            if (whitelist.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPlaceholder(String token) {
        if (StrUtil.isBlank(token)) {
            return true;
        }
        return PLACEHOLDER_TOKENS.contains(StrUtil.trim(token).toLowerCase());
    }

    private static String cleanupMarks(String s) {
        s = s.replaceAll("\u0000[\\s、，,/／;；]*", "");
        s = s.replaceAll("[\\s、，,/／;；]*\u0000", "");
        s = s.replace(REMOVAL_MARK, "");
        s = s.replaceAll("([：:])\\s*[、，,/／;；]+", "$1");
        s = s.replaceAll("[、，,/／;；]{2,}", "、");
        return StrUtil.trim(s);
    }
}
