package cn.tolim.righthand.consumer.director.controller;

import cn.tolim.righthand.application.core.director.DirectorException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {DirectorController.class, DirectorGuestController.class})
public class DirectorErrorAdvice {
    @ExceptionHandler(DirectorException.class)
    public ResponseEntity<AjaxResult> business(DirectorException error) {
        log.info(Messages.get(
                "log.consumer.director.controller.director_error_advice.1", error.getErrorCode(), error.getStatus()));
        AjaxResult result = new AjaxResult(
                error.getStatus(),
                error.getMessage(),
                Map.of(
                        "errorCode",
                        error.getErrorCode(),
                        "retryable",
                        error.getStatus() == 429 || error.getStatus() == 503));
        return ResponseEntity.status(error.getStatus())
                .header("Cache-Control", "no-store")
                .body(result);
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        IllegalArgumentException.class,
        com.alibaba.fastjson2.JSONException.class,
        ClassCastException.class
    })
    public ResponseEntity<AjaxResult> invalid(Exception ignored) {
        return business(DirectorException.invalid());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<AjaxResult> duplicate() {
        return business(DirectorException.conflict("IDEMPOTENCY_CONFLICT"));
    }

    @ExceptionHandler(cn.tolim.righthand.support.exception.ServiceException.class)
    public ResponseEntity<AjaxResult> permission() {
        return business(DirectorException.denied());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AjaxResult> unavailable(Exception error) {
        log.error(Messages.get(
                "log.consumer.director.controller.director_error_advice.2",
                error.getClass().getSimpleName()));
        return business(new DirectorException(
                "DEPENDENCY_UNAVAILABLE",
                503,
                Messages.get("error.consumer.director.controller.director_error_advice.1")));
    }
}
