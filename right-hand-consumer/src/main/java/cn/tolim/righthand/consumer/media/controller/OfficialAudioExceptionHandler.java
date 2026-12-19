package cn.tolim.righthand.consumer.media.controller;

import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(0)
@RestControllerAdvice(assignableTypes = {OfficialAudioController.class, OfficialAudioAdminController.class})
public class OfficialAudioExceptionHandler {
    @ExceptionHandler(ServiceException.class)
    public AjaxResult service(ServiceException failure) {
        MediaPreparationErrorCode code = MediaPreparationErrorCode.read(failure.getDetailMessage());
        if (code == null)
            return failure.getCode() == null
                    ? AjaxResult.error(failure.getMessage())
                    : AjaxResult.error(failure.getCode(), failure.getMessage());
        AjaxResult result = AjaxResult.error(HttpStatus.BAD_REQUEST, failure.getMessage());
        result.put("data", Map.of("errorCode", code.name(), "retryable", false));
        return result;
    }
}
