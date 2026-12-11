package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.error.HttpStatus;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Locale;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> handleBizException(BizException exception, HttpServletRequest request,
                                                                Locale locale) {
        log.info("request failed method={} path={} code={} traceId={}", request.getMethod(),
                request.getRequestURI(), exception.code(), traceId());
        return ResponseEntity.status(exception.httpStatus().code()).body(ApiResponse.failure(locale, exception));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception, HttpServletRequest request,
                                                                  Locale locale) {
        log.info("request rejected method={} path={} code={} traceId={}", request.getMethod(),
                request.getRequestURI(), CommunalErrorCode.INVALID_ARGUMENT.code(), traceId());
        return ResponseEntity.badRequest().body(ApiResponse.failure(locale, CommunalErrorCode.INVALID_ARGUMENT));
    }

    @ExceptionHandler(SseCursorGoneException.class)
    public ResponseEntity<ApiResponse<Void>> handleSseCursorGone(SseCursorGoneException exception,
                                                                 HttpServletRequest request) {
        log.info("request failed method={} path={} code={} traceId={}", request.getMethod(),
                request.getRequestURI(), SseCursorGoneException.CODE, traceId());
        return ResponseEntity.status(HttpStatus.GONE.code())
                .body(ApiResponse.failure(SseCursorGoneException.CODE, exception.getMessage()));
    }

    @ExceptionHandler(RangeNotSatisfiableException.class)
    public ResponseEntity<ApiResponse<Void>> handleRangeNotSatisfiable(RangeNotSatisfiableException exception,
                                                                       HttpServletRequest request) {
        log.info("request failed method={} path={} code={} traceId={}", request.getMethod(),
                request.getRequestURI(), RangeNotSatisfiableException.CODE, traceId());
        return ResponseEntity.status(org.springframework.http.HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                .body(ApiResponse.failure(RangeNotSatisfiableException.CODE, exception.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception exception,
                                                                      HttpServletRequest request) {
        log.error("request failed method={} path={} code={} traceId={}", request.getMethod(),
                request.getRequestURI(), CommunalErrorCode.INTERNAL_ERROR.code(), traceId(), exception);
        return ResponseEntity.status(CommunalErrorCode.INTERNAL_ERROR.httpStatus().code())
                .body(ApiResponse.failure(CommunalErrorCode.INTERNAL_ERROR));
    }

    private static String traceId() {
        return RequestContextHolder.currentOrEmpty().map(RequestContext::traceId).orElse(null);
    }
}
