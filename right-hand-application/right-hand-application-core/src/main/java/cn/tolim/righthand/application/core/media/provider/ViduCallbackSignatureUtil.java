package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.function.Function;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class ViduCallbackSignatureUtil {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String SIGNED_HEADERS_SPLIT = ";";

    private ViduCallbackSignatureUtil() {}

    public static boolean verify(
            String httpMethod,
            String callbackUrl,
            String date,
            String signedHeaders,
            String signature,
            String secretKey,
            Function<String, String> headerValueGetter) {
        if (StrUtil.hasBlank(httpMethod, callbackUrl, date, signedHeaders, signature, secretKey)
                || headerValueGetter == null) {
            return false;
        }
        String expected = sign(httpMethod, callbackUrl, date, signedHeaders, secretKey, headerValueGetter);
        if (expected == null) {
            return false;
        }
        return constantTimeEquals(expected, signature.trim());
    }

    public static String sign(
            String httpMethod,
            String callbackUrl,
            String date,
            String signedHeaders,
            String secretKey,
            Function<String, String> headerValueGetter) {
        try {
            URI uri = URI.create(callbackUrl.trim());
            String path = StrUtil.isBlank(uri.getRawPath()) ? "/" : uri.getRawPath();
            String query = uri.getRawQuery() == null ? "" : uri.getRawQuery();
            StringBuilder sb = new StringBuilder();
            sb.append(httpMethod).append('\n');
            sb.append(path).append('\n');
            sb.append(query).append('\n');
            sb.append(ViduConstants.CALLBACK_ACCESS_KEY).append('\n');
            sb.append(date).append('\n');
            for (String header : signedHeaders.split(SIGNED_HEADERS_SPLIT)) {
                String name = header.trim();
                if (name.isEmpty()) {
                    continue;
                }
                String value = headerValueGetter.apply(name);
                sb.append(name).append(':').append(value == null ? "" : value).append('\n');
            }
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
