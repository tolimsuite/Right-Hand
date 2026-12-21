package cn.tolim.righthand.application.core.script.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Data;

public final class ScriptEpisodeSplitter {

    private static final String ORDINAL_CHARS = "0-9零一二三四五六七八九十百千两〇";

    private static final Pattern SAMPLE_ORDINAL = Pattern.compile("[" + ORDINAL_CHARS + "]+");

    private static final String TITLE_SEPARATOR = "[\\s:：\\-—~·、.。]*";

    private static final Pattern POSSIBLE_EPISODE_HEADING =
            Pattern.compile("^\\s*(?:#{1,6}\\s+)?第[\\p{Zs}\\t]*[\\p{Nd}零一二三四五六七八九十百千两〇]+"
                    + "[\\p{Zs}\\t]*[集话](?:\\s*$|[\\s:：—–\\-、.。].*$)");

    public static int firstMalformedHeadingLine(String text, String episodeKeyword) {
        String keyword = StrUtil.blankToDefault(
                        episodeKeyword, Messages.get("error.application_core.script.helper.script_episode_splitter.1"))
                .trim();
        if (!SAMPLE_ORDINAL.matcher(keyword).find()) {
            return 0;
        }
        Pattern expected = buildLinePattern(keyword);
        int line = 0;
        for (String value : (Iterable<String>) text.lines()::iterator) {
            line++;
            if (POSSIBLE_EPISODE_HEADING.matcher(value).matches()
                    && !expected.matcher(value).matches()) {
                return line;
            }
        }
        return 0;
    }

    private ScriptEpisodeSplitter() {}

    @Data
    public static class EpisodeSegment {
        private int sequenceNo;
        private String rawOrdinal;
        private int headingLine;
        private boolean bodyPresent;
        private String title;
        private String content;
        private int sourceCharStart;
        private int sourceCharEnd;
    }

    public static List<EpisodeSegment> split(String scriptText, String episodeKeyword) {
        String keyword = StrUtil.blankToDefault(
                        episodeKeyword, Messages.get("error.application_core.script.helper.script_episode_splitter.1"))
                .trim();
        Pattern linePattern = buildLinePattern(keyword);

        List<EpisodeSegment> segments = new ArrayList<>();
        StringBuilder preface = new StringBuilder();
        EpisodeSegment current = null;
        StringBuilder currentContent = null;

        Matcher lineBreak = Pattern.compile("\\r?\\n").matcher(scriptText);
        int lineStart = 0;
        int lineNumber = 1;
        while (true) {
            boolean hasLineBreak = lineBreak.find(lineStart);
            int lineEnd = hasLineBreak ? lineBreak.start() : scriptText.length();
            String line = scriptText.substring(lineStart, lineEnd);
            Matcher matcher = linePattern.matcher(line);
            if (matcher.matches()) {
                if (Objects.nonNull(current)) {
                    current.setBodyPresent(!currentContent.toString().isBlank());
                    current.setContent(currentContent.toString().strip());
                    current.setSourceCharEnd(lineStart);
                    segments.add(current);
                }
                current = new EpisodeSegment();
                current.setSequenceNo(segments.size() + 1);
                current.setHeadingLine(lineNumber);
                current.setSourceCharStart(lineStart);
                current.setRawOrdinal(matcher.groupCount() >= 2 ? StrUtil.trimToNull(matcher.group(1)) : null);
                current.setTitle(StrUtil.trimToNull(matcher.group(matcher.groupCount())));
                currentContent = new StringBuilder();
            } else if (Objects.isNull(current)) {
                preface.append(line).append('\n');
            } else {
                currentContent.append(line).append('\n');
            }
            if (!hasLineBreak) {
                break;
            }
            lineStart = lineBreak.end();
            lineNumber++;
        }
        if (Objects.nonNull(current)) {
            current.setBodyPresent(!currentContent.toString().isBlank());
            current.setContent(currentContent.toString().strip());
            current.setSourceCharEnd(scriptText.length());
            segments.add(current);
        }
        String prefaceText = preface.toString().strip();
        if (!segments.isEmpty() && StrUtil.isNotBlank(prefaceText)) {
            EpisodeSegment first = segments.get(0);
            first.setSourceCharStart(0);
            first.setContent(
                    StrUtil.isBlank(first.getContent()) ? prefaceText : prefaceText + "\n\n" + first.getContent());
        }
        return segments;
    }

    public static String summarize(String content, int maxLength) {
        if (StrUtil.isBlank(content)) {
            return "";
        }
        String compact = content.replaceAll("\\s+", "");
        if (compact.length() <= maxLength) {
            return compact;
        }
        return compact.substring(0, maxLength) + "...";
    }

    private static Pattern buildLinePattern(String keyword) {
        Matcher ordinal = SAMPLE_ORDINAL.matcher(keyword);
        if (ordinal.find()) {
            String prefix = keyword.substring(0, ordinal.start());
            String suffix = keyword.substring(ordinal.end());
            return Pattern.compile("^\\s*" + quoteIfNotEmpty(prefix)
                    + "([" + ORDINAL_CHARS + "]+)" + quoteIfNotEmpty(suffix)
                    + "(?:[\\s:：\\-—~·、.。]+(.*?))?\\s*$");
        }
        return Pattern.compile("^\\s*" + Pattern.quote(keyword) + TITLE_SEPARATOR + "(.*?)\\s*$");
    }

    private static String quoteIfNotEmpty(String part) {
        return StrUtil.isEmpty(part) ? "" : Pattern.quote(part);
    }
}
