package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;

import java.util.Locale;

public record ApiResponse<T>(String code, String message, T data, String traceId) {

    public static final String SUCCESS_CODE = "OK";
    public static final String SUCCESS_MESSAGE = "OK";

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, data, currentTraceId());
    }

    public static ApiResponse<Void> success() {
        return success(null);
    }

    public static <T> ApiResponse<T> failure(ErrorCode errorCode) {
        return failure(errorCode, ErrorMessageResolver.formatDefault(errorCode));
    }

    public static <T> ApiResponse<T> failure(Locale locale, ErrorCode errorCode) {
        return failure(errorCode, ErrorMessageResolver.DEFAULT.resolve(locale, errorCode));
    }

    public static <T> ApiResponse<T> failure(Locale locale, BizException exception) {
        return failure(exception.errorCode(), ErrorMessageResolver.DEFAULT.resolve(locale, exception.errorCode(),
                exception.arguments().toArray()));
    }

    public static <T> ApiResponse<T> failure(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.code(), message, null, currentTraceId());
    }

    public static <T> ApiResponse<T> failure(String code, String message) {
        return new ApiResponse<>(code, message, null, currentTraceId());
    }

    private static String currentTraceId() {
        return RequestContextHolder.currentOrEmpty().map(RequestContext::traceId).orElse(null);
    }
}
