package com.righthand.notification.service.webhook;

import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class NotificationWebhookSigner {
    public static final String SIGNATURE_HEADER = "X-Right-Hand-Signature";
    public static final String DELIVERY_ID_HEADER = "X-Right-Hand-Delivery-ID";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    private final byte[] secret;

    public NotificationWebhookSigner(String signingSecret) {
        this.secret = signingSecret == null || signingSecret.isBlank()
                ? null
                : signingSecret.getBytes(StandardCharsets.UTF_8);
    }

    public void applyHeaders(HttpRequest.Builder builder, long deliveryId, byte[] payload) {
        builder.header(DELIVERY_ID_HEADER, Long.toString(deliveryId));
        if (secret != null) {
            builder.header(SIGNATURE_HEADER, SIGNATURE_PREFIX + sign(payload));
        }
    }

    private String sign(byte[] payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(payload));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HmacSHA256 is unavailable for webhook signing", exception);
        }
    }
}
