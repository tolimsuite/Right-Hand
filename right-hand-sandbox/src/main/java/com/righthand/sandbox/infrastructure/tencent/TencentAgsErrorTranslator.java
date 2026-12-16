package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.NotFoundException;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import java.util.Locale;

final class TencentAgsErrorTranslator {
    private static final int MAX_REMOTE_MESSAGE_LENGTH = 240;

    private TencentAgsErrorTranslator() {
    }

    static DomainException translate(TencentCloudSDKException exception) {
        String errorCode = exception.getErrorCode() == null ? "" : exception.getErrorCode().strip();
        String message = clean(exception.getMessage());
        if (errorCode.startsWith("ResourceNotFound")) {
            return new NotFoundException(
                    "SANDBOX_REMOTE_NOT_FOUND",
                    detail("The sandbox was not found by the provider", errorCode, message));
        }
        if (errorCode.startsWith("AuthFailure") || errorCode.startsWith("UnauthorizedOperation")) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_AUTH_FAILED",
                    detail("The sandbox provider rejected the configured credentials", errorCode, message),
                    exception);
        }
        if (errorCode.startsWith("LimitExceeded") || errorCode.startsWith("RequestLimitExceeded")) {
            return new SandboxDomainException(
                    "SANDBOX_RATE_LIMITED",
                    detail("The sandbox provider rate limit was reached. Retry later", errorCode, message),
                    exception);
        }
        if (errorCode.startsWith("InvalidParameter")
                || errorCode.startsWith("MissingParameter")
                || errorCode.startsWith("UnsupportedOperation")) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_REJECTED",
                    detail("The sandbox provider rejected the request", errorCode, message),
                    exception);
        }
        if (errorCode.startsWith("ResourceInUse")
                || errorCode.startsWith("FailedOperation.DuplicateRequest")
                || errorCode.startsWith("FailedOperation.RequestInProgress")) {
            return new ConflictException(
                    "SANDBOX_REMOTE_CONFLICT",
                    detail("The sandbox provider reported a state conflict", errorCode, message));
        }
        if (errorCode.startsWith("InternalError")
                || errorCode.startsWith("ResourceUnavailable")
                || errorCode.startsWith("FailedOperation.DependencyUnavailable")) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_UNAVAILABLE",
                    detail("The sandbox provider is unavailable", errorCode, message),
                    exception);
        }
        if (errorCode.isEmpty()) {
            if (message.toLowerCase(Locale.ROOT).contains("timeout")) {
                return new SandboxDomainException(
                        "SANDBOX_TIMEOUT", "The sandbox provider request timed out.", exception);
            }
            return new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox provider could not be reached.", exception);
        }
        return new SandboxDomainException(
                "SANDBOX_UPSTREAM_ERROR",
                detail("The sandbox provider returned an error", errorCode, message),
                exception);
    }

    private static String detail(String base, String errorCode, String message) {
        StringBuilder description = new StringBuilder(base);
        if (!errorCode.isEmpty()) {
            description.append(" [").append(errorCode).append(']');
        }
        if (!message.isEmpty()) {
            description.append(": ").append(message);
        }
        return description.toString();
    }

    private static String clean(String message) {
        if (message == null) {
            return "";
        }
        String cleaned = message.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').strip();
        return cleaned.length() > MAX_REMOTE_MESSAGE_LENGTH
                ? cleaned.substring(0, MAX_REMOTE_MESSAGE_LENGTH) + "..."
                : cleaned;
    }
}
