package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

public final class CanvasImageEditTaskGuard {
    private CanvasImageEditTaskGuard() {}

    public static boolean isProtectionPending(RightHandMediaTask task) {
        return task != null && isProtectionPending(task.getStatus(), task.getOssUrl(), task.getRequestJson());
    }

    public static boolean isProtectionPending(String status, String ossUrl, String requestJson) {
        if (!"SUCCEEDED".equals(status) || !blank(ossUrl) || blank(requestJson)) {
            return false;
        }
        try {
            JSONObject request = JSON.parseObject(requestJson);
            String capabilityCode = request == null ? null : request.getString("capabilityCode");
            return "image_inpainting".equalsIgnoreCase(capabilityCode)
                    || "image_outpainting".equalsIgnoreCase(capabilityCode)
                    || "image_layer_decomposition".equalsIgnoreCase(capabilityCode);
        } catch (RuntimeException ignored) {
            return requestJson.contains("image_inpainting")
                    || requestJson.contains("image_outpainting")
                    || requestJson.contains("image_layer_decomposition");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
