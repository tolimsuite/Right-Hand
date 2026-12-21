package cn.tolim.righthand.core.web.exception;

import cn.tolim.righthand.communal.core.text.Convert;
import cn.tolim.righthand.communal.exception.DemoModeException;
import cn.tolim.righthand.communal.utils.MessageUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.html.EscapeUtil;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.error(Messages.get("log.core.web.exception.global_exception_handler.1", requestURI, e.getMessage()));
        return AjaxResult.error(HttpStatus.FORBIDDEN, MessageUtils.message("error.forbidden"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public AjaxResult handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.2", requestURI, e.getMethod()));
        return AjaxResult.error(HttpStatus.BAD_METHOD, MessageUtils.message("error.method.not.supported"));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public AjaxResult handleNotFoundException(Exception e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.3", requestURI));
        return AjaxResult.error(HttpStatus.NOT_FOUND, MessageUtils.message("error.not.found"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult handleHttpMessageNotReadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.4", requestURI, e.getMessage()));
        return AjaxResult.error(HttpStatus.BAD_REQUEST, MessageUtils.message("error.request.body.invalid"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public AjaxResult handleMissingServletRequestParameter(
            MissingServletRequestParameterException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.5", requestURI, e.getParameterName()));
        return AjaxResult.error(HttpStatus.BAD_REQUEST, MessageUtils.message("error.missing.parameter"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public AjaxResult handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.6", requestURI, e.getContentType()));
        return AjaxResult.error(HttpStatus.UNSUPPORTED_TYPE, MessageUtils.message("error.media.type.not.supported"));
    }

    @ExceptionHandler(ServiceException.class)
    public AjaxResult handleServiceException(ServiceException e, HttpServletRequest request) {
        log.error(e.getMessage(), e);
        Integer code = e.getCode();
        AjaxResult result =
                StringUtils.isNotNull(code) ? AjaxResult.error(code, e.getMessage()) : AjaxResult.error(e.getMessage());
        if (e.getClientErrorData() != null) result.put(AjaxResult.DATA_TAG, e.getClientErrorData());
        return result;
    }

    @ExceptionHandler(MissingPathVariableException.class)
    public AjaxResult handleMissingPathVariableException(MissingPathVariableException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.error(Messages.get("log.core.web.exception.global_exception_handler.7", requestURI), e);
        return AjaxResult.error(MessageUtils.message("error.missing.path.variable"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult handleMethodArgumentTypeMismatchException(
            MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        String value = Convert.toStr(e.getValue());
        if (StringUtils.isNotEmpty(value)) {
            value = EscapeUtil.clean(value);
        }
        log.error(
                Messages.get(
                        "log.core.web.exception.global_exception_handler.8",
                        requestURI,
                        e.getName(),
                        e.getRequiredType().getName(),
                        value),
                e);
        return AjaxResult.error(MessageUtils.message("error.argument.type.mismatch"));
    }

    @ExceptionHandler(RuntimeException.class)
    public AjaxResult handleRuntimeException(RuntimeException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        if (isClientAbort(e)) {
            log.info(Messages.get("log.core.web.exception.global_exception_handler.9", requestURI));
            return null;
        }
        log.error(Messages.get("log.core.web.exception.global_exception_handler.10", requestURI), e);
        String message = e.getMessage();
        if (isSafeBusinessMessage(message)) {
            return AjaxResult.error(message);
        }
        return AjaxResult.error(MessageUtils.message("error.system.busy"));
    }

    @ExceptionHandler(Exception.class)
    public AjaxResult handleException(Exception e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        if (isClientAbort(e)) {
            log.info(Messages.get("log.core.web.exception.global_exception_handler.9", requestURI));
            return null;
        }
        log.error(Messages.get("log.core.web.exception.global_exception_handler.11", requestURI), e);
        String message = e.getMessage();
        if (isSafeBusinessMessage(message)) {
            return AjaxResult.error(message);
        }
        return AjaxResult.error(MessageUtils.message("error.system.busy"));
    }

    private static final int SAFE_MESSAGE_MAX_LENGTH = 50;

    private static final String[] UNSAFE_MESSAGE_TOKENS = {
        "exception",
        "null",
        "###",
        "java.",
        "com.",
        "org.",
        "sun.",
        "jakarta.",
        "springframework",
        "sql",
        "select ",
        "insert ",
        "update ",
        "delete ",
        "from ",
        "\tat ",
        "nested",
        "caused by",
        "http",
        "0x"
    };

    private boolean isSafeBusinessMessage(String message) {
        if (StringUtils.isBlank(message)) {
            return false;
        }
        if (message.length() > SAFE_MESSAGE_MAX_LENGTH) {
            return false;
        }
        if (message.indexOf('\n') >= 0
                || message.indexOf('\r') >= 0
                || message.indexOf('\t') >= 0
                || message.indexOf('"') >= 0) {
            return false;
        }
        String lower = message.toLowerCase();
        for (String token : UNSAFE_MESSAGE_TOKENS) {
            if (lower.contains(token)) {
                return false;
            }
        }
        if (lower.matches(".*[a-z]\\.[a-z].*")) {
            return false;
        }
        return true;
    }

    private boolean isClientAbort(Throwable e) {
        Throwable cur = e;
        int depth = 0;
        while (cur != null && depth < 10) {
            String cn = cur.getClass().getName();
            if (cn.contains("ClientAbortException")
                    || cn.contains("AsyncRequestNotUsableException")
                    || cn.contains("AsyncRequestTimeoutException")) {
                return true;
            }
            String msg = cur.getMessage();
            if (StringUtils.isNotEmpty(msg)) {
                String lower = msg.toLowerCase();
                if (lower.contains("broken pipe") || msg.contains("断开的管道") || lower.contains("connection reset")) {
                    return true;
                }
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    @ExceptionHandler(BindException.class)
    public AjaxResult handleBindException(BindException e) {
        logInvalidRequest(e.getBindingResult());
        String message =
                e.getAllErrors().isEmpty() ? null : e.getAllErrors().get(0).getDefaultMessage();
        if (StringUtils.isEmpty(message)) {
            message = MessageUtils.message("error.validation");
        }
        return AjaxResult.error(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public AjaxResult handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        BindingResult bindingResult = e.getBindingResult();
        logInvalidRequest(bindingResult);
        FieldError fieldError = bindingResult == null ? null : bindingResult.getFieldError();
        if (fieldError == null) {
            return AjaxResult.error(HttpStatus.BAD_REQUEST, MessageUtils.message("error.validation"));
        }
        String message = fieldError.getDefaultMessage();
        if (StringUtils.isEmpty(message)) {
            message = MessageUtils.message("error.validation");
        }
        return AjaxResult.error(HttpStatus.BAD_REQUEST, message);
    }

    private void logInvalidRequest(BindingResult bindingResult) {
        FieldError fieldError = bindingResult == null ? null : bindingResult.getFieldError();
        log.error(Messages.get(
                "log.core.web.exception.global_exception_handler.12",
                bindingResult == null ? "unknown" : bindingResult.getObjectName(),
                fieldError == null ? "unknown" : fieldError.getField()));
    }

    @ExceptionHandler(ApiCryptoException.class)
    public AjaxResult handleApiCryptoException(ApiCryptoException e, HttpServletRequest request) {
        log.error(Messages.get(
                "log.core.web.exception.global_exception_handler.13", request.getRequestURI(), e.getMessage()));
        return AjaxResult.error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(DemoModeException.class)
    public AjaxResult handleDemoModeException(DemoModeException e) {
        return AjaxResult.error(MessageUtils.message("error.demo.mode"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public AjaxResult handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e, HttpServletRequest request) {
        log.warn(
                Messages.get(
                        "log.core.web.exception.global_exception_handler.14",
                        request.getRequestURI(),
                        e.getMaxUploadSize()),
                e);
        return AjaxResult.error(
                HttpStatus.ERROR, Messages.get("message.core.web.exception.global_exception_handler.1"));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public AjaxResult handleDuplicateKeyException(DuplicateKeyException e, HttpServletRequest request) {
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.15", request.getRequestURI()), e);
        return AjaxResult.error(Messages.get("message.core.web.exception.global_exception_handler.2"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public AjaxResult handleDataIntegrityViolation(DataIntegrityViolationException e, HttpServletRequest request) {
        log.warn(Messages.get("log.core.web.exception.global_exception_handler.16", request.getRequestURI()), e);
        return AjaxResult.error(Messages.get("message.core.web.exception.global_exception_handler.3"));
    }
}
