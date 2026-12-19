package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.util.StrUtil;
import java.util.ArrayList;
import java.util.List;

public final class SubtitleScreenSplitter {

    private SubtitleScreenSplitter() {}

    private static final int DEFAULT_MAX_CHARS = 10;

    private static final int MIN_SCREEN_CHARS = 7;

    private static final int MAX_SCREEN_CHARS = 12;

    private static final String SENTENCE_END_MARKS = "。！？!?；;…";

    private static final String CLAUSE_MARKS = "，,、";

    private static final String TRAILING_MARKS = "”』」’）)】]》>\"'";

    public static List<String> split(String text, int maxChars) {
        List<String> screens = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return screens;
        }
        int configuredLimit = maxChars > 0 ? maxChars : DEFAULT_MAX_CHARS;
        int limit = Math.max(MIN_SCREEN_CHARS, Math.min(configuredLimit, MAX_SCREEN_CHARS));
        for (String line : text.split("\\R")) {
            String trimmedLine = line.trim();
            if (trimmedLine.isEmpty()) {
                continue;
            }
            List<String> lineScreens = new ArrayList<>();
            for (String sentence : splitByMarks(trimmedLine, SENTENCE_END_MARKS)) {
                if (charCount(sentence) <= limit) {
                    lineScreens.add(sentence);
                    continue;
                }
                for (String clause : splitByMarks(sentence, CLAUSE_MARKS)) {
                    if (charCount(clause) <= limit) {
                        lineScreens.add(clause);
                        continue;
                    }
                    lineScreens.addAll(splitEvenly(clause, limit));
                }
            }
            screens.addAll(rebalanceShortScreens(lineScreens));
        }
        return screens;
    }

    private static List<String> rebalanceShortScreens(List<String> screens) {
        if (screens.isEmpty()) {
            return screens;
        }
        boolean alreadyBalanced = screens.stream().allMatch(screen -> {
            int count = charCount(screen);
            return count >= MIN_SCREEN_CHARS && count <= MAX_SCREEN_CHARS;
        });
        if (alreadyBalanced) {
            return screens;
        }
        String combined = String.join("", screens);
        if (charCount(combined) <= MAX_SCREEN_CHARS) {
            return List.of(combined);
        }
        return splitEvenly(combined, MAX_SCREEN_CHARS);
    }

    public static int charCount(String text) {
        return StrUtil.isEmpty(text) ? 0 : text.codePointCount(0, text.length());
    }

    private static List<String> splitByMarks(String text, String marks) {
        List<String> parts = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            buffer.append(current);
            if (marks.indexOf(current) < 0) {
                continue;
            }
            while (i + 1 < text.length() && isBoundaryFollower(text.charAt(i + 1), marks)) {
                buffer.append(text.charAt(++i));
            }
            appendPart(parts, buffer);
        }
        appendPart(parts, buffer);
        return parts;
    }

    private static boolean isBoundaryFollower(char ch, String marks) {
        return marks.indexOf(ch) >= 0 || TRAILING_MARKS.indexOf(ch) >= 0;
    }

    private static void appendPart(List<String> parts, StringBuilder buffer) {
        String part = buffer.toString().trim();
        buffer.setLength(0);
        if (part.isEmpty()) {
            return;
        }
        if (hasContent(part) || parts.isEmpty()) {
            parts.add(part);
            return;
        }
        parts.set(parts.size() - 1, parts.get(parts.size() - 1) + part);
    }

    private static boolean hasContent(String part) {
        for (int i = 0; i < part.length(); i++) {
            char ch = part.charAt(i);
            if (Character.isWhitespace(ch)
                    || SENTENCE_END_MARKS.indexOf(ch) >= 0
                    || CLAUSE_MARKS.indexOf(ch) >= 0
                    || TRAILING_MARKS.indexOf(ch) >= 0) {
                continue;
            }
            return true;
        }
        return false;
    }

    private static List<String> splitEvenly(String text, int limit) {
        int total = charCount(text);
        int screens = (total + limit - 1) / limit;
        List<String> result = new ArrayList<>(screens);
        int base = total / screens;
        int extra = total % screens;
        int codePointIndex = 0;
        for (int i = 0; i < screens; i++) {
            int size = base + (i < extra ? 1 : 0);
            int begin = text.offsetByCodePoints(0, codePointIndex);
            int end = text.offsetByCodePoints(0, codePointIndex + size);
            result.add(text.substring(begin, end));
            codePointIndex += size;
        }
        return result;
    }
}
