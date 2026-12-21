package cn.tolim.righthand.communal.moderation.tencent;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.communal.moderation.ImageModerationClient;
import cn.tolim.righthand.communal.moderation.ModerationRequest;
import cn.tolim.righthand.communal.moderation.ModerationResult;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.communal.moderation.exception.ImageModerationException;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import cn.tolim.righthand.communal.moderation.util.ImageNormalizer;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TencentImageModerationClient implements ImageModerationClient {
    private static final String SERVICE = "ims";

    private static final String HOST = "ims.tencentcloudapi.com";

    private static final String ENDPOINT = "https://" + HOST;

    private static final String ACTION = "ImageModeration";

    private static final String VERSION = "2020-12-29";

    private static final String PROVIDER_TENCENT = "tencent";

    private static final int CONNECT_TIMEOUT_MS = 3000;

    private static final int READ_TIMEOUT_MS = 5000;

    private static final int DOWNLOAD_READ_TIMEOUT_MS = 8000;

    private static final int MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024;

    private static final int MAX_DATA_ID_LEN = 64;

    private static final Set<String> IMAGE_FAULT_CODES = Set.of(
            "InvalidParameter.InvalidImageContent",
            "InvalidParameterValue.InvalidImageContent",
            "InvalidParameterValue.InvalidContent",
            "InvalidParameterValue.InvalidFileContentSize",
            "InvalidParameterValue.EmptyImageContent",
            "ResourceUnavailable.ImageDownloadError",
            "ResourceUnavailable.InvalidImageContent",
            "InvalidParameter.ImageAspectRatioTooLarge",
            "InvalidParameter.ImageDataTooSmall",
            "InvalidParameter.ImageSizeTooSmall",
            "InvalidParameterValue.ImageSizeTooSmall");

    private static final Set<String> AUTH_ERROR_PREFIXES = Set.of("AuthFailure", "UnauthorizedOperation");

    private final ImageModerationConfigManager configManager;

    @Override
    public boolean enabled() {
        ImageModerationProperties props = configManager.getProperties();
        if (Objects.isNull(props) || !props.isEnabled()) {
            return false;
        }
        return PROVIDER_TENCENT.equalsIgnoreCase(props.getProvider())
                && StrUtil.isNotBlank(props.getTencentSecretId())
                && StrUtil.isNotBlank(props.getTencentSecretKey());
    }

    @Override
    public ModerationResult moderate(ModerationRequest req) {
        return doModerate(configManager.getProperties(), req);
    }

    public ModerationResult moderateWith(ImageModerationProperties tmpProps, ModerationRequest req) {
        if (Objects.isNull(tmpProps)) {
            log.error(Messages.get("log.communal.moderation.tencent.tencent_image_moderation_client.1"));
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.1"));
        }
        return doModerate(tmpProps, req);
    }

    private ModerationResult doModerate(ImageModerationProperties props, ModerationRequest req) {
        boolean hasBytes = Objects.nonNull(req.getFileContent()) && req.getFileContent().length > 0;
        boolean hasUrl = StrUtil.isNotBlank(req.getFileUrl()) && isHttpUrl(req.getFileUrl());

        if (!hasBytes && !hasUrl) {
            log.error(Messages.get(
                    "log.communal.moderation.tencent.tencent_image_moderation_client.2",
                    req.getBizSource(),
                    req.getUserId()));
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.2"));
        }

        if (!hasUrl) {
            byte[] normalized = ImageNormalizer.normalizeToJpeg(req.getFileContent());
            ModerationResult r = callImsAndParse(props, buildBase64Payload(normalized, req));
            if (r.isError()) {
                logAndThrow(r, "bytes");
            }
            return r;
        }

        ModerationResult r1 = callImsAndParse(props, buildUrlPayload(req.getFileUrl(), req));
        if (!r1.isError()) {
            return r1;
        }
        if (isAuthError(r1.getErrorCode())) {
            logAndThrow(r1, "url");
        }
        if (!isImageFault(r1.getErrorCode())) {
            logAndThrow(r1, "url");
        }

        log.warn(Messages.get(
                "log.communal.moderation.tencent.tencent_image_moderation_client.3",
                r1.getErrorCode(),
                req.getFileUrl(),
                req.getBizSource()));
        byte[] raw;
        try {
            raw = downloadBytes(req.getFileUrl());
        } catch (ImageModerationException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.moderation.tencent.tencent_image_moderation_client.4",
                            req.getFileUrl(),
                            e.getMessage()),
                    e);
            throw new ImageModerationException(
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.3"), e);
        }
        byte[] normalized = ImageNormalizer.normalizeToJpeg(raw);

        ModerationResult r2 = callImsAndParse(props, buildBase64Payload(normalized, req));
        if (r2.isError()) {
            if (isImageFault(r2.getErrorCode())) {
                log.error(Messages.get(
                        "log.communal.moderation.tencent.tencent_image_moderation_client.5",
                        r2.getErrorCode(),
                        req.getFileUrl(),
                        req.getBizSource()));
                throw new ImageModerationException(
                        Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.3"));
            }
            logAndThrow(r2, "base64-retry");
        }
        return r2;
    }

    private void logAndThrow(ModerationResult r, String stage) {
        log.error(Messages.get(
                "log.communal.moderation.tencent.tencent_image_moderation_client.6",
                stage,
                r.getErrorCode(),
                r.getErrorMessage()));
        if (isAuthError(r.getErrorCode())) {
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.4"));
        }
        if (isImageFault(r.getErrorCode())) {
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.3"));
        }
        throw new ImageModerationException(
                Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.5"));
    }

    private boolean isImageFault(String code) {
        return StrUtil.isNotBlank(code) && IMAGE_FAULT_CODES.contains(code);
    }

    private boolean isAuthError(String code) {
        if (StrUtil.isBlank(code)) {
            return false;
        }
        for (String prefix : AUTH_ERROR_PREFIXES) {
            if (code.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private boolean isHttpUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        String lower = url.toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    private String buildUrlPayload(String url, ModerationRequest req) {
        JSONObject payload = new JSONObject();
        payload.put("Type", "IMAGE");
        payload.put("FileUrl", url);
        payload.put("DataId", buildDataId(req.getUserId()));
        return payload.toJSONString();
    }

    private String buildBase64Payload(byte[] bytes, ModerationRequest req) {
        JSONObject payload = new JSONObject();
        payload.put("Type", "IMAGE");
        payload.put("FileContent", Base64.getEncoder().encodeToString(bytes));
        payload.put("DataId", buildDataId(req.getUserId()));
        return payload.toJSONString();
    }

    private byte[] downloadBytes(String url) {
        try (HttpResponse response = HttpRequest.get(url)
                .header("User-Agent", "RightHand-ImageModeration/1.0")
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(DOWNLOAD_READ_TIMEOUT_MS)
                .execute()) {
            if (!response.isOk()) {
                log.error(Messages.get(
                        "log.communal.moderation.tencent.tencent_image_moderation_client.7",
                        url,
                        response.getStatus()));
                throw new ImageModerationException(
                        Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.3"));
            }
            byte[] bytes = response.bodyBytes();
            if (Objects.isNull(bytes) || bytes.length == 0) {
                log.error(Messages.get("log.communal.moderation.tencent.tencent_image_moderation_client.8", url));
                throw new ImageModerationException(
                        Messages.get("error.communal.moderation.fetch.image_bytes_fetcher.3"));
            }
            if (bytes.length > MAX_DOWNLOAD_BYTES) {
                log.error(Messages.get(
                        "log.communal.moderation.tencent.tencent_image_moderation_client.9", url, bytes.length));
                throw new ImageModerationException(
                        Messages.get("error.communal.moderation.fetch.image_bytes_fetcher.4"));
            }
            return bytes;
        }
    }

    private ModerationResult callImsAndParse(ImageModerationProperties props, String payloadJson) {
        long timestampSec = System.currentTimeMillis() / 1000L;
        Map<String, String> headers = TencentCloudTc3Signer.buildHeaders(
                SERVICE,
                HOST,
                ACTION,
                VERSION,
                props.getTencentRegion(),
                payloadJson,
                props.getTencentSecretId(),
                props.getTencentSecretKey(),
                timestampSec);
        String body;
        try (HttpResponse response = HttpRequest.post(ENDPOINT)
                .addHeaders(headers)
                .body(payloadJson)
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .execute()) {
            body = response.body();
        } catch (Exception e) {
            log.error(
                    Messages.get("log.communal.moderation.tencent.tencent_image_moderation_client.10", e.getMessage()),
                    e);
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.6"), e);
        }
        return parseResponse(body);
    }

    public ConnectivityProbeResult probeConnectivity(ImageModerationProperties props) {
        if (Objects.isNull(props)
                || StrUtil.isBlank(props.getTencentSecretId())
                || StrUtil.isBlank(props.getTencentSecretKey())) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.mgt.config.test.tester.image_moderation_tester.1"), null);
        }
        JSONObject payload = new JSONObject();
        payload.put("Type", "IMAGE");
        payload.put("DataId", buildDataId(null));
        String body;
        try {
            long timestampSec = System.currentTimeMillis() / 1000L;
            Map<String, String> headers = TencentCloudTc3Signer.buildHeaders(
                    SERVICE,
                    HOST,
                    ACTION,
                    VERSION,
                    props.getTencentRegion(),
                    payload.toJSONString(),
                    props.getTencentSecretId(),
                    props.getTencentSecretKey(),
                    timestampSec);
            try (HttpResponse response = HttpRequest.post(ENDPOINT)
                    .addHeaders(headers)
                    .body(payload.toJSONString())
                    .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                    .setReadTimeout(READ_TIMEOUT_MS)
                    .execute()) {
                body = response.body();
            }
        } catch (Exception e) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.4"),
                    e.getClass().getSimpleName() + ":" + e.getMessage());
        }
        return interpretProbe(body);
    }

    private ConnectivityProbeResult interpretProbe(String body) {
        if (StrUtil.isBlank(body)) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.7"), null);
        }
        JSONObject response;
        try {
            JSONObject root = JSON.parseObject(body);
            response = Objects.isNull(root) ? null : root.getJSONObject("Response");
        } catch (Exception e) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.8"),
                    StrUtil.brief(body, 200));
        }
        if (Objects.isNull(response)) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.9"),
                    StrUtil.brief(body, 200));
        }
        JSONObject error = response.getJSONObject("Error");
        if (Objects.isNull(error)) {
            return ConnectivityProbeResult.ok(
                    Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"),
                    "RequestId=" + response.getString("RequestId"));
        }
        String code = StrUtil.trimToEmpty(error.getString("Code"));
        String message = StrUtil.trimToEmpty(error.getString("Message"));
        String detail = code + ":" + message;
        if (isAuthError(code)) {
            return ConnectivityProbeResult.fail(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.10"), detail);
        }
        return ConnectivityProbeResult.ok(
                Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.2"), detail);
    }

    private ModerationResult parseResponse(String body) {
        if (StrUtil.isBlank(body)) {
            log.error(Messages.get("log.communal.moderation.tencent.tencent_image_moderation_client.11"));
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.7"));
        }
        JSONObject response;
        try {
            JSONObject root = JSON.parseObject(body);
            response = Objects.isNull(root) ? null : root.getJSONObject("Response");
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.moderation.tencent.tencent_image_moderation_client.12",
                            StrUtil.length(body),
                            e.getMessage()),
                    e);
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.8"), e);
        }
        if (Objects.isNull(response)) {
            log.error(Messages.get(
                    "log.communal.moderation.tencent.tencent_image_moderation_client.13", StrUtil.length(body)));
            throw new ImageModerationException(
                    Messages.get("error.communal.moderation.tencent.tencent_image_moderation_client.9"));
        }
        JSONObject error = response.getJSONObject("Error");
        if (Objects.nonNull(error)) {
            String code = error.getString("Code");
            String message = error.getString("Message");
            ModerationResult r = ModerationResult.error(code, message);
            r.setRawJson(body);
            return r;
        }
        ModerationResult result = new ModerationResult();
        result.setSuggestion(response.getString("Suggestion"));
        result.setLabel(response.getString("Label"));
        result.setSubLabel(response.getString("SubLabel"));
        result.setScore(response.getInteger("Score"));
        result.setFileMd5(response.getString("FileMD5"));
        result.setRequestId(response.getString("RequestId"));
        result.setRawJson(body);
        return result;
    }

    private String buildDataId(Long userId) {
        String prefix = Objects.isNull(userId) ? "0" : String.valueOf(userId);
        String dataId = prefix + "_" + System.currentTimeMillis();
        if (dataId.length() > MAX_DATA_ID_LEN) {
            dataId = dataId.substring(0, MAX_DATA_ID_LEN);
        }
        return dataId;
    }

    public static class ConnectivityProbeResult {
        private final boolean ok;

        private final String message;

        private final String detail;

        private ConnectivityProbeResult(boolean ok, String message, String detail) {
            this.ok = ok;
            this.message = message;
            this.detail = detail;
        }

        public static ConnectivityProbeResult ok(String message, String detail) {
            return new ConnectivityProbeResult(true, message, detail);
        }

        public static ConnectivityProbeResult fail(String message, String detail) {
            return new ConnectivityProbeResult(false, message, detail);
        }

        public boolean isOk() {
            return ok;
        }

        public String getMessage() {
            return message;
        }

        public String getDetail() {
            return detail;
        }
    }
}
