package cn.tolim.righthand.application.core.platform.util;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

public final class RichTextSanitizer {
    private static final Safelist ALLOWED = Safelist.relaxed()
            .addTags("s", "u", "span", "hr")
            .addAttributes("img", "width", "height")
            .addAttributes("td", "colspan", "rowspan")
            .preserveRelativeLinks(true);

    private RichTextSanitizer() {}

    public static String sanitize(String content) {
        return content == null ? null : Jsoup.clean(content, "https://relative.invalid/", ALLOWED);
    }
}
