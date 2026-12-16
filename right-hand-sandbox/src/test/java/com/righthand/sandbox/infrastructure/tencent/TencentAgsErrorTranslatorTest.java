package com.righthand.sandbox.infrastructure.tencent;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.NotFoundException;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;

class TencentAgsErrorTranslatorTest {
    @Test
    void mapsResourceNotFoundToNotFound() {
        DomainException translated = translate(new TencentCloudSDKException(
                "sandbox instance not found", "request-1", "ResourceNotFound.SandboxInstance"));

        assertThat(translated).isInstanceOf(NotFoundException.class);
        assertThat(translated.code()).isEqualTo("SANDBOX_REMOTE_NOT_FOUND");
        assertThat(translated.getMessage())
                .contains("ResourceNotFound.SandboxInstance", "sandbox instance not found");
    }

    @Test
    void mapsInvalidParameterToRejected() {
        DomainException translated = translate(new TencentCloudSDKException(
                "Timeout is invalid", "request-2", "InvalidParameterValue.Timeout"));

        assertThat(translated.code()).isEqualTo("SANDBOX_UPSTREAM_REJECTED");
        assertThat(translated.getMessage()).contains("InvalidParameterValue.Timeout");
    }

    @Test
    void mapsAuthRateLimitAndUnavailableErrors() {
        assertThat(translate(new TencentCloudSDKException("bad signature", "r", "AuthFailure.SignatureFailure")).code())
                .isEqualTo("SANDBOX_UPSTREAM_AUTH_FAILED");
        assertThat(translate(new TencentCloudSDKException("quota", "r", "LimitExceeded.SandboxInstance")).code())
                .isEqualTo("SANDBOX_RATE_LIMITED");
        assertThat(translate(new TencentCloudSDKException("busy", "r", "InternalError.InternalError")).code())
                .isEqualTo("SANDBOX_UPSTREAM_UNAVAILABLE");
        assertThat(translate(new TencentCloudSDKException("busy", "r", "ResourceUnavailable.SandboxTool")).code())
                .isEqualTo("SANDBOX_UPSTREAM_UNAVAILABLE");
    }

    @Test
    void mapsResourceInUseToConflict() {
        DomainException translated = translate(new TencentCloudSDKException(
                "in use", "request-3", "ResourceInUse.SandboxTool"));

        assertThat(translated).isInstanceOf(ConflictException.class);
        assertThat(translated.code()).isEqualTo("SANDBOX_REMOTE_CONFLICT");
    }

    @Test
    void mapsUnknownServerErrorToUpstreamError() {
        DomainException translated = translate(new TencentCloudSDKException("boom", "r", "Unknown.Failure"));

        assertThat(translated.code()).isEqualTo("SANDBOX_UPSTREAM_ERROR");
        assertThat(translated.getMessage()).contains("Unknown.Failure", "boom");
    }

    @Test
    void mapsClientSideNetworkAndTimeoutFailures() {
        DomainException timeout = translate(
                new TencentCloudSDKException("java.net.SocketTimeoutException-Read timed out", new SocketTimeoutException()));
        assertThat(timeout.code()).isEqualTo("SANDBOX_TIMEOUT");

        DomainException unavailable = translate(new TencentCloudSDKException("java.net.ConnectException-Connection refused"));
        assertThat(unavailable.code()).isEqualTo("SANDBOX_UNAVAILABLE");
    }

    private static DomainException translate(TencentCloudSDKException exception) {
        return TencentAgsErrorTranslator.translate(exception);
    }
}
