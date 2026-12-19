package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.utils.file.FileUtils;
import jakarta.servlet.http.HttpServletResponse;
import java.io.UnsupportedEncodingException;

public final class AttachmentDownloadNames {

    private AttachmentDownloadNames() {}

    public static String asciiToken(String rawName, String fallback) {
        if (StrUtil.isBlank(rawName)) {
            return fallback;
        }
        String token = rawName.trim().replaceAll("[^A-Za-z0-9_-]", "");
        return StrUtil.isBlank(token) ? fallback : token;
    }

    public static void writeAttachmentHeader(HttpServletResponse response, String asciiFileName, String displayFileName)
            throws UnsupportedEncodingException {
        String display = StrUtil.blankToDefault(displayFileName, asciiFileName);
        response.addHeader("Access-Control-Expose-Headers", "Content-Disposition,download-filename");
        response.setHeader(
                "Content-disposition",
                "attachment; filename=\"" + asciiFileName + "\"; filename*=utf-8''" + FileUtils.percentEncode(display));
        response.setHeader("download-filename", asciiFileName);
    }
}
