package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KlingSubmissionFailureRecorder {

    private final KlingTerminalFailureRecorder failureRecorder;

    public boolean record(RightHandMediaTask task, Exception exception) {
        if (task == null
                || !KlingConstants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(task.getProtocol()))
                || !(exception instanceof ServiceException serviceException)
                || serviceException.getCode() == null
                || StrUtil.isBlank(serviceException.getDetailMessage())) {
            return false;
        }
        try {
            failureRecorder.record(
                    task.getId(), task.getModelName(), serviceException.getCode(), serviceException.getDetailMessage());
        } catch (Exception recordException) {
            log.warn(
                    "Kling submission failure sample record ignored, taskId={}, errorType={}",
                    task.getId(),
                    recordException.getClass().getSimpleName());
        }
        return true;
    }
}
