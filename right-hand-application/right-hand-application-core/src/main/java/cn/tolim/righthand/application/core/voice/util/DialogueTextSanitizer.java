package cn.tolim.righthand.application.core.voice.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.text.RichTextNormalizer;
import java.util.regex.Pattern;

public final class DialogueTextSanitizer {
    private DialogueTextSanitizer() {}

    private static final int ROLE_MARK_MAX_LEN = 50;

    private static final Pattern AUDIO_REF_PLACEHOLDER = Pattern.compile("@音频\\d+\\[[^\\]]*\\]");

    private static final Pattern SEGMENT_SEPARATOR = Pattern.compile("\\s*[|｜]\\s*");

    private static final Pattern LEADING_ROLE_MARK =
            Pattern.compile("(?m)^\\s*[\\[【][^\\]】\\n]{1," + ROLE_MARK_MAX_LEN + "}[\\]】]\\s*(?:说\\s*)?[:：]?\\s*");

    private static final Pattern LEADING_DIALOGUE_LABEL = Pattern.compile("(?m)^\\s*台词\\s*[:：]\\s*");

    private static final Pattern EXCESSIVE_NEWLINES = Pattern.compile("\\n{3,}");

    private static final Pattern NO_DIALOGUE_PLACEHOLDER =
            Pattern.compile("^[\\s(（\\[【]*(?:无|无台词|暂无|暂无台词|N/A|无对白)[\\s)）\\]】。.！!]*$", Pattern.CASE_INSENSITIVE);

    public static boolean isNoDialoguePlaceholder(String text) {
        if (StrUtil.isBlank(text)) {
            return false;
        }
        String plainText = RichTextNormalizer.toPlainText(text);
        return StrUtil.isNotBlank(plainText)
                && NO_DIALOGUE_PLACEHOLDER.matcher(plainText).matches();
    }

    public static String sanitize(String rawText) {
        if (StrUtil.isBlank(rawText)) {
            return "";
        }
        String cleaned = RichTextNormalizer.toPlainText(rawText);
        cleaned = AUDIO_REF_PLACEHOLDER.matcher(cleaned).replaceAll("");
        cleaned = SEGMENT_SEPARATOR.matcher(cleaned).replaceAll("\n");
        cleaned = LEADING_DIALOGUE_LABEL.matcher(cleaned).replaceAll("");
        cleaned = LEADING_ROLE_MARK.matcher(cleaned).replaceAll("");
        cleaned = EXCESSIVE_NEWLINES.matcher(cleaned).replaceAll("\n\n");
        cleaned = cleaned.strip();
        if (isNoDialoguePlaceholder(cleaned)) {
            return "";
        }
        return cleaned;
    }
}
