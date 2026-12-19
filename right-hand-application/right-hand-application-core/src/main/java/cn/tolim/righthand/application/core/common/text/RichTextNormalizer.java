package cn.tolim.righthand.application.core.common.text;

import cn.hutool.core.util.EscapeUtil;
import cn.hutool.core.util.StrUtil;
import java.util.regex.Pattern;

public final class RichTextNormalizer {
    private RichTextNormalizer() {}

    private static final Pattern HTML_COMMENT = Pattern.compile("(?s)<!--.*?-->");

    private static final Pattern BLOCK_TAG =
            Pattern.compile("(?i)</?(?:p|br|div|li|ul|ol|dl|dt|dd|tr|td|th|table|thead|tbody|h[1-6]"
                    + "|section|article|header|footer|blockquote|pre|hr)(?:\\s[^<>]*)?/?>");

    private static final Pattern INLINE_TAG = Pattern.compile("(?i)</?[a-z][a-z0-9]{0,15}(?:\\s[^<>]*)?/?>");

    private static final Pattern NON_BREAKING_SPACE = Pattern.compile("[\\u00A0\\u2007\\u202F]");

    private static final Pattern TRAILING_SPACES = Pattern.compile("(?m)[ \\t]+$");

    private static final Pattern LEADING_SPACES = Pattern.compile("(?m)^[ \\t]+");

    public static String toPlainText(String richText) {
        if (StrUtil.isBlank(richText)) {
            return richText;
        }
        String text = HTML_COMMENT.matcher(richText).replaceAll("");
        text = BLOCK_TAG.matcher(text).replaceAll("\n");
        text = INLINE_TAG.matcher(text).replaceAll("");
        text = EscapeUtil.unescapeHtml4(text);
        text = NON_BREAKING_SPACE.matcher(text).replaceAll(" ");
        text = LEADING_SPACES.matcher(text).replaceAll("");
        text = TRAILING_SPACES.matcher(text).replaceAll("");
        return text.strip();
    }
}
