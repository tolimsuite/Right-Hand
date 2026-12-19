package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.text.RichTextNormalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Data;
import org.springframework.stereotype.Component;

@Component
public class StoryboardAudioReferenceResolver {
    private static final int ROLE_MARK_MAX_LEN = 50;

    private static final Pattern SEGMENT_SEPARATOR = Pattern.compile("\\s*[|｜\\n]\\s*");

    private static final Pattern LEADING_DIALOGUE_LABEL = Pattern.compile("^\\s*台词\\s*[:：]\\s*");

    private static final Pattern LEADING_ROLE_MARK =
            Pattern.compile("^\\s*[\\[【]([^\\]】\\n]{1," + ROLE_MARK_MAX_LEN + "})[\\]】]\\s*");

    private static final Pattern SAY_PREFIX = Pattern.compile("^\\s*(?:说\\s*)?[:：]?\\s*");

    private static final Pattern SPEED_SUFFIX = Pattern.compile("[，,]\\s*语速([^。.\\n，,]{1,30})[。.]?\\s*$");

    private static final char[][] QUOTE_PAIRS = {
        {'\u201C', '\u201D'},
        {'"', '"'},
        {'「', '」'},
        {'『', '』'}
    };

    public List<DialogueSegment> parse(String dialogueText) {
        List<DialogueSegment> segments = new ArrayList<>();
        if (StrUtil.isBlank(dialogueText)) {
            return segments;
        }
        String plainText = RichTextNormalizer.toPlainText(dialogueText);
        if (StrUtil.isBlank(plainText)) {
            return segments;
        }
        String[] rawSegments = SEGMENT_SEPARATOR.split(plainText);
        int index = 0;
        for (String rawSegment : rawSegments) {
            if (StrUtil.isBlank(rawSegment)) {
                continue;
            }
            DialogueSegment segment = parseSegment(rawSegment.strip());
            if (segment == null) {
                continue;
            }
            segment.setIndex(++index);
            segments.add(segment);
        }
        return segments;
    }

    private DialogueSegment parseSegment(String rawSegment) {
        DialogueSegment segment = new DialogueSegment();
        segment.setRawSegment(rawSegment);
        String rest = rawSegment;

        rest = LEADING_DIALOGUE_LABEL.matcher(rest).replaceFirst("");

        Matcher roleMark = LEADING_ROLE_MARK.matcher(rest);
        if (roleMark.find()) {
            applyRoleMark(segment, roleMark.group(1));
            rest = rest.substring(roleMark.end());
        }

        if (StoryboardAudioPlaceholders.contains(rest)) {
            segment.setAudioRefN(StoryboardAudioPlaceholders.firstIndex(rest));
            rest = StoryboardAudioPlaceholders.removeAll(rest);
        }

        if (StrUtil.isNotBlank(segment.getRoleRef())) {
            rest = SAY_PREFIX.matcher(rest).replaceFirst("");
        }

        Matcher speed = SPEED_SUFFIX.matcher(rest);
        if (speed.find()) {
            segment.setSpeedHint(StrUtil.trimToNull(speed.group(1)));
            rest = rest.substring(0, speed.start());
        }

        rest = unquote(rest.strip());
        if (StrUtil.isBlank(rest)) {
            return null;
        }
        segment.setText(rest);
        segment.setCharCount(rest.length());
        return segment;
    }

    private void applyRoleMark(DialogueSegment segment, String markContent) {
        String content = StrUtil.trimToEmpty(markContent);
        if (StrUtil.isBlank(content)) {
            return;
        }
        String[] parts = content.split("[，,]", 2);
        String roleRef = StrUtil.trimToNull(parts[0]);
        segment.setRoleRef(roleRef);
        if (parts.length > 1) {
            segment.setEmotionHint(StrUtil.trimToNull(parts[1]));
        }
        if (StrUtil.isNotBlank(roleRef)) {
            int underscore = roleRef.indexOf('_');
            segment.setRoleName(underscore > 0 ? roleRef.substring(0, underscore) : roleRef);
        }
    }

    private String unquote(String text) {
        if (StrUtil.isBlank(text) || text.length() < 2) {
            return text;
        }
        char first = text.charAt(0);
        char last = text.charAt(text.length() - 1);
        for (char[] pair : QUOTE_PAIRS) {
            if (first == pair[0] && last == pair[1]) {
                return text.substring(1, text.length() - 1).strip();
            }
        }
        return text;
    }

    @Data
    public static class DialogueSegment {
        private int index;

        private String roleRef;

        private String roleName;

        private String emotionHint;

        private String speedHint;

        private Integer audioRefN;

        private String text;

        private int charCount;

        private String rawSegment;

        public boolean isNarration() {
            return StrUtil.isBlank(roleRef);
        }
    }
}
