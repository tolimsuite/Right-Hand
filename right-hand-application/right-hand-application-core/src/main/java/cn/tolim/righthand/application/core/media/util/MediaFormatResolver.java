package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import java.net.URI;
import java.util.Locale;

public final class MediaFormatResolver {
    private MediaFormatResolver() {}

    public static String resolveFormat(String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        try {
            String path = StrUtil.nullToEmpty(URI.create(url).getPath());
            int dot = path.lastIndexOf('.');
            if (dot <= path.lastIndexOf('/') || dot == path.length() - 1) {
                return null;
            }
            return path.substring(dot + 1).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
