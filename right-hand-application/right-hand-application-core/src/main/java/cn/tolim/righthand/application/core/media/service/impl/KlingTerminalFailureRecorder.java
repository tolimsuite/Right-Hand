package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class KlingTerminalFailureRecorder {

    public void record(Long taskId, String modelName, String rawErrorMessage) {
        record(taskId, modelName, -1, rawErrorMessage);
    }

    public void record(Long taskId, String modelName, int httpStatus, String rawErrorMessage) {
        if (StrUtil.isBlank(rawErrorMessage)) {
            return;
        }
        try {
            String sanitized = MediaTaskPayloadSanitizer.sanitizeForStorage(rawErrorMessage);
            if (StrUtil.isNotBlank(sanitized)) {
                ErrorNormalizer.normalize(
                        taskId == null ? null : String.valueOf(taskId),
                        KlingConstants.PROVIDER_CODE,
                        modelName,
                        httpStatus,
                        sanitized);
            }
        } catch (Exception ex) {
            log.warn(
                    "Kling terminal failure sample record ignored, taskId={}, errorType={}",
                    taskId,
                    ex.getClass().getSimpleName());
        }
    }
}
