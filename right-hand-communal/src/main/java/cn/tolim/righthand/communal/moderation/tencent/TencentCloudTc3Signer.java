package cn.tolim.righthand.communal.moderation.tencent;

import cn.hutool.core.util.HexUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class TencentCloudTc3Signer {
    private static final String ALGORITHM = "TC3-HMAC-SHA256";

    private static final String CONTENT_TYPE = "application/json; charset=utf-8";

    private static final String TC3_REQUEST = "tc3_request";

    private TencentCloudTc3Signer() {}

    public static Map<String, String> buildHeaders(
            String service,
            String host,
            String action,
            String version,
            String region,
            String payloadJson,
            String secretId,
            String secretKey,
            long timestampSec) {
        try {
            String httpRequestMethod = "POST";
            String canonicalUri = "/";
            String canonicalQueryString = "";
            String canonicalHeaders = "content-type:" + CONTENT_TYPE + "\n" + "host:" + host + "\n";
            String signedHeaders = "content-type;host";
            String hashedRequestPayload = sha256Hex(payloadJson);
            String canonicalRequest = httpRequestMethod + "\n"
                    + canonicalUri + "\n"
                    + canonicalQueryString + "\n"
                    + canonicalHeaders + "\n"
                    + signedHeaders + "\n"
                    + hashedRequestPayload;

            String date = formatUtcDate(timestampSec);
            String credentialScope = date + "/" + service + "/" + TC3_REQUEST;
            String hashedCanonicalRequest = sha256Hex(canonicalRequest);
            String stringToSign =
                    ALGORITHM + "\n" + timestampSec + "\n" + credentialScope + "\n" + hashedCanonicalRequest;

            byte[] secretDate = hmac256(("TC3" + secretKey).getBytes(StandardCharsets.UTF_8), date);
            byte[] secretService = hmac256(secretDate, service);
            byte[] secretSigning = hmac256(secretService, TC3_REQUEST);
            String signature = HexUtil.encodeHexStr(hmac256(secretSigning, stringToSign));

            String authorization = ALGORITHM + " "
                    + "Credential=" + secretId + "/" + credentialScope + ", "
                    + "SignedHeaders=" + signedHeaders + ", "
                    + "Signature=" + signature;

            Map<String, String> headers = new HashMap<>();
            headers.put("Authorization", authorization);
            headers.put("Content-Type", CONTENT_TYPE);
            headers.put("Host", host);
            headers.put("X-TC-Action", action);
            headers.put("X-TC-Timestamp", String.valueOf(timestampSec));
            headers.put("X-TC-Version", version);
            headers.put("X-TC-Region", region);
            return headers;
        } catch (Exception e) {
            throw new RuntimeException(Messages.get("error.communal.moderation.tencent.tencent_cloud_tc3_signer.1"), e);
        }
    }

    private static String sha256Hex(String input) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
        return HexUtil.encodeHexStr(hash);
    }

    private static byte[] hmac256(byte[] key, String msg) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, mac.getAlgorithm());
        mac.init(secretKeySpec);
        return mac.doFinal(msg.getBytes(StandardCharsets.UTF_8));
    }

    private static String formatUtcDate(long timestampSec) {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd");
        formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formatter.format(new Date(timestampSec * 1000L));
    }
}
