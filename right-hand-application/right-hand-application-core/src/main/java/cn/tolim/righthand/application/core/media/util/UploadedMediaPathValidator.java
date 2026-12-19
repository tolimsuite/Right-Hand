package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;

public final class UploadedMediaPathValidator {
    private UploadedMediaPathValidator() {}

    public static boolean isLegalRelativePath(String relativeUrl) {
        if (StrUtil.isBlank(relativeUrl)) {
            return false;
        }
        if (StrUtil.startWithIgnoreCase(relativeUrl, "http://")
                || StrUtil.startWithIgnoreCase(relativeUrl, "https://")) {
            return false;
        }
        return StrUtil.startWith(relativeUrl, "/")
                && !StrUtil.startWith(relativeUrl, "//")
                && !StrUtil.startWith(relativeUrl, "/\\")
                && !relativeUrl.contains("..");
    }
}
