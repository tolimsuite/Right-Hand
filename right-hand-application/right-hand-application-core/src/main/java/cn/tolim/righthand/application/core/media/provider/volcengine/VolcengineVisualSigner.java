package cn.tolim.righthand.application.core.media.provider.volcengine;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class VolcengineVisualSigner {

    private static final String ALGORITHM = "HMAC-SHA256";
    private static final String SCOPE_SUFFIX = "request";
    private static final DateTimeFormatter LONG_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter SHORT_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final String HMAC_SHA256 = "HmacSHA256";

    private VolcengineVisualSigner() {}

    public static Map<String, String> sign(
            String accessKey,
            String secretKey,
            String region,
            String service,
            String host,
            String method,
            String canonicalUri,
            Map<String, String> queryParams,
            String contentType,
            String body) {
        if (StrUtil.isBlank(accessKey) || StrUtil.isBlank(secretKey)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.volcengine.volcengine_visual_signer.1"));
        }
        if (StrUtil.isBlank(region) || StrUtil.isBlank(service) || StrUtil.isBlank(host)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.volcengine.volcengine_visual_signer.2"));
        }

        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String longDate = LONG_DATE_FORMATTER.format(now);
        String shortDate = SHORT_DATE_FORMATTER.format(now);

        String payload = body == null ? "" : body;
        String payloadHash = hexSha256(payload.getBytes(StandardCharsets.UTF_8));

        Map<String, String> headersForSign = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headersForSign.put("Host", host);
        if (StrUtil.isNotBlank(contentType)) {
            headersForSign.put("Content-Type", contentType);
        }
        headersForSign.put("X-Date", longDate);
        headersForSign.put("X-Content-Sha256", payloadHash);

        String canonicalQuery = buildCanonicalQuery(queryParams);

        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeadersSb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : headersForSign.entrySet()) {
            String lowerKey = entry.getKey().toLowerCase(Locale.ROOT);
            canonicalHeaders
                    .append(lowerKey)
                    .append(':')
                    .append(entry.getValue().trim())
                    .append('\n');
            if (!first) {
                signedHeadersSb.append(';');
            }
            signedHeadersSb.append(lowerKey);
            first = false;
        }
        String signedHeaders = signedHeadersSb.toString();

        String canonicalRequest = method.toUpperCase(Locale.ROOT)
                + '\n'
                + (StrUtil.isBlank(canonicalUri) ? "/" : canonicalUri)
                + '\n'
                + canonicalQuery
                + '\n'
                + canonicalHeaders
                + '\n'
                + signedHeaders
                + '\n'
                + payloadHash;

        String scope = shortDate + '/' + region + '/' + service + '/' + SCOPE_SUFFIX;
        String stringToSign = ALGORITHM
                + '\n'
                + longDate
                + '\n'
                + scope
                + '\n'
                + hexSha256(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] kDate = hmacSha256(secretKey.getBytes(StandardCharsets.UTF_8), shortDate);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        byte[] kSigning = hmacSha256(kService, SCOPE_SUFFIX);

        String signature = toHex(hmacSha256(kSigning, stringToSign));

        String authorization = ALGORITHM
                + " Credential=" + accessKey + '/' + scope
                + ", SignedHeaders=" + signedHeaders
                + ", Signature=" + signature;

        Map<String, String> outHeaders = new LinkedHashMap<>();
        outHeaders.put("Host", host);
        if (StrUtil.isNotBlank(contentType)) {
            outHeaders.put("Content-Type", contentType);
        }
        outHeaders.put("X-Date", longDate);
        outHeaders.put("X-Content-Sha256", payloadHash);
        outHeaders.put("Authorization", authorization);
        return outHeaders;
    }

    private static String buildCanonicalQuery(Map<String, String> queryParams) {
        if (queryParams == null || queryParams.isEmpty()) {
            return "";
        }
        TreeMap<String, String> sorted = new TreeMap<>(queryParams);
        List<String> parts = new java.util.ArrayList<>(sorted.size());
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            String k = urlEncode(entry.getKey());
            String v = urlEncode(entry.getValue() == null ? "" : entry.getValue());
            parts.add(k + '=' + v);
        }
        return String.join("&", parts);
    }

    private static String urlEncode(String value) {
        String encoded = URLEncoder.encode(value, StandardCharsets.UTF_8);
        return encoded.replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
    }

    private static String hexSha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.media.provider.volcengine.volcengine_visual_signer.3"), e);
        }
    }

    private static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(key, HMAC_SHA256));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.media.provider.volcengine.volcengine_visual_signer.4"), e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    public static List<String> signedHeaderKeys() {
        return Arrays.asList("Host", "Content-Type", "X-Date", "X-Content-Sha256", "Authorization");
    }
}
