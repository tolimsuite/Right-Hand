package com.righthand.server.web;

import com.righthand.core.web.ApiErrorResponse;
import com.righthand.core.web.TraceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class AssetUploadExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(AssetUploadExceptionHandler.class);

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> tooLarge(
            MaxUploadSizeExceededException exception, HttpServletRequest request) {
        String traceId = TraceContext.traceId(request);
        LOG.info("Client error method={} path={} code=ASSET_UPLOAD_TOO_LARGE traceId={}",
                request.getMethod(), request.getRequestURI(), traceId);
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiErrorResponse.of(
                        "ASSET_UPLOAD_TOO_LARGE",
                        "Uploaded asset exceeds the maximum allowed size.",
                        traceId));
    }
}
