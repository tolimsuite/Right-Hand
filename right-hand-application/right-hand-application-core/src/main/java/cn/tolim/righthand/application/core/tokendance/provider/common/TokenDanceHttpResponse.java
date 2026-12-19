package cn.tolim.righthand.application.core.tokendance.provider.common;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class TokenDanceHttpResponse {
    private final int statusCode;
    private final String contentType;
    private final byte[] body;
    private final String recoveryAction;

    public TokenDanceHttpResponse(int statusCode, String contentType, byte[] body, String recoveryAction) {
        this.statusCode = statusCode;
        this.contentType = contentType;
        this.body = body == null ? new byte[0] : Arrays.copyOf(body, body.length);
        this.recoveryAction = recoveryAction;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getBody() {
        return Arrays.copyOf(body, body.length);
    }

    public InputStream openBodyStream() {
        return new ByteArrayInputStream(body);
    }

    public String bodyUtf8() {
        return new String(body, StandardCharsets.UTF_8);
    }

    public String getRecoveryAction() {
        return recoveryAction;
    }

    public boolean isSuccessful() {
        return statusCode >= 200 && statusCode < 300;
    }
}
