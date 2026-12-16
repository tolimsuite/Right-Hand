package com.righthand.server.web;

import com.righthand.core.web.ApiErrorResponse;
import com.righthand.core.web.FieldViolation;
import com.righthand.core.web.TraceContext;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.UnauthorizedException;
import com.righthand.support.error.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiErrorResponse> notFound(NotFoundException exception, HttpServletRequest request) {
        return clientError(HttpStatus.NOT_FOUND, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiErrorResponse> unauthorized(UnauthorizedException exception, HttpServletRequest request) {
        return clientError(HttpStatus.UNAUTHORIZED, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiErrorResponse> forbidden(ForbiddenException exception, HttpServletRequest request) {
        return clientError(HttpStatus.FORBIDDEN, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> conflict(ConflictException exception, HttpServletRequest request) {
        return clientError(HttpStatus.CONFLICT, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ApiErrorResponse> validation(ValidationException exception, HttpServletRequest request) {
        return clientError(HttpStatus.BAD_REQUEST, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiErrorResponse> domain(DomainException exception, HttpServletRequest request) {
        return clientError(HttpStatus.BAD_REQUEST, exception.code(), exception.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> accessDenied(AccessDeniedException exception, HttpServletRequest request) {
        return clientError(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "You do not have permission to perform this action.", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> invalidBody(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        List<FieldViolation> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toFieldViolation)
                .toList();
        String traceId = TraceContext.traceId(request);
        LOG.info("Client error method={} path={} code=VALIDATION_FAILED traceId={}",
                request.getMethod(), request.getRequestURI(), traceId);
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiErrorResponse(
                        "VALIDATION_FAILED", "Request validation failed.", traceId, fields));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiErrorResponse> malformed(Exception exception, HttpServletRequest request) {
        return clientError(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Request is malformed.", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> dataConflict(
            DataIntegrityViolationException exception,
            HttpServletRequest request) {
        return clientError(HttpStatus.CONFLICT, "RESOURCE_CONFLICT", "The resource conflicts with current data.", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected(Exception exception, HttpServletRequest request) {
        String traceId = TraceContext.traceId(request);
        LOG.error("Server error method={} path={} traceId={}",
                request.getMethod(), request.getRequestURI(), traceId, exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiErrorResponse.of("INTERNAL_ERROR", "An unexpected error occurred.", traceId));
    }

    private static ResponseEntity<ApiErrorResponse> clientError(
            HttpStatus status,
            String code,
            String message,
            HttpServletRequest request) {
        String traceId = TraceContext.traceId(request);
        LOG.info("Client error method={} path={} code={} traceId={}",
                request.getMethod(), request.getRequestURI(), code, traceId);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiErrorResponse.of(code, message, traceId));
    }

    private static FieldViolation toFieldViolation(FieldError error) {
        String message = error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage();
        return new FieldViolation(error.getField(), message);
    }
}
