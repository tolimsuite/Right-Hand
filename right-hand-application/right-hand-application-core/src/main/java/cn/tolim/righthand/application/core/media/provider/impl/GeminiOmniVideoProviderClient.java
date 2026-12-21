package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.GeminiOmniInteractionsCodec;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.application.core.media.util.TrustedMediaProbe;
import cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.Base64;
import java.util.LinkedHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class GeminiOmniVideoProviderClient implements VideoProviderClient {
    private final TrustedMediaProbe mediaProbe;

    @Override
    public String protocol() {
        return GeminiOmniInteractionsCodec.PROTOCOL;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo model) {
        return GeminiOmniInteractionsCodec.capability(model)
                .path("maxReferenceImages")
                .asInt(0);
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo model) {
        return GeminiOmniInteractionsCodec.capability(model)
                .path("maxReferenceVideos")
                .asInt(0);
    }

    @Override
    public boolean requiresVerifiedMetadataForQuote() {
        return true;
    }

    @Override
    public boolean hasTrustedMetadataForQuote(MediaVideoGenerateRequest request) {
        if (request.sourceVideoIds() == null || request.sourceVideoIds().isEmpty()) return true;
        return request.getResolvedReferenceVideos() != null
                && request.getResolvedReferenceVideos().size()
                        == request.sourceVideoIds().size()
                && request.getResolvedReferenceVideos().stream()
                        .allMatch(video -> video.getDurationMs() != null
                                && video.getDurationMs() > 0
                                && video.getWidth() != null
                                && video.getWidth() > 0
                                && video.getHeight() != null
                                && video.getHeight() > 0);
    }

    @Override
    public void normalizeRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        var capability = GeminiOmniInteractionsCodec.capability(model);
        if (request.getDurationSeconds() == null
                && capability.path("supportsDuration").asBoolean(false)
                && capability.has("defaultDurationSeconds"))
            request.setDurationSeconds(capability.path("defaultDurationSeconds").intValue());
        if (StrUtil.isBlank(request.getAspectRatio())
                && capability.path("supportsAspectRatio").asBoolean(false))
            request.setAspectRatio(capability.path("defaultAspectRatio").asText(""));
        if (request.getOptions() == null) request.setOptions(new LinkedHashMap<>());
        request.getOptions()
                .putIfAbsent(
                        "resolution",
                        request.getOptions()
                                .getOrDefault(
                                        "targetResolution",
                                        capability.path("defaultSizeCode").asText()));
    }

    @Override
    public void validateRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        validateRequest(model, request, false);
    }

    @Override
    public void validateRequest(AiModelConfigVo model, MediaVideoGenerateRequest request, boolean planned) {
        if (StrUtil.isBlank(model.getApiKey()))
            throw ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.9"));
        ProviderEndpointUtils.buildSubmitUrl(model.getBaseUrl(), model.getApiSuffix());
        ProviderEndpointUtils.normalizeTaskQueryTemplate(model.getTaskQuerySuffix());
        GeminiOmniInteractionsCodec.validate(model, request, planned);
    }

    @Override
    public void prepareSubmitRequest(
            AiModelConfigVo model, MediaVideoGenerateRequest request, Long mediaTaskId, String submissionTraceId) {
        if (GeminiOmniInteractionsCodec.capability(model)
                .path("interactionsIdempotency")
                .asBoolean(false))
            request.setProviderIdempotencyKey(
                    StrUtil.blankToDefault(submissionTraceId, "right-hand-media-" + mediaTaskId));
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        validateRequest(model, request);
        ReferencePromptSanitizer.sanitizeInPlaceForIndexedMedia(
                request,
                GeminiOmniInteractionsCodec.images(request).size(),
                request.getResolvedReferenceVideos() == null
                        ? 0
                        : request.getResolvedReferenceVideos().size(),
                0);
        var mapped =
                ModelConfiguredRequestBody.apply(model, GeminiOmniInteractionsCodec.build(model, request), request);
        String body = JSON.toJSONString(mapped);
        org.slf4j.LoggerFactory.getLogger("media-image-input")
                .info(Messages.get(
                        "log.application_core.media.provider.impl.gemini_omni_video_provider_client.1",
                        request.getProviderIdempotencyKey(),
                        JSON.toJSONString(GeminiOmniInteractionsCodec.requestAudit(mapped, body))));
        HttpRequest http = authenticate(
                        HttpRequest.post(
                                ProviderEndpointUtils.buildSubmitUrl(model.getBaseUrl(), model.getApiSuffix())),
                        model)
                .body(body);
        if (GeminiOmniInteractionsCodec.capability(model)
                        .path("interactionsIdempotency")
                        .asBoolean(false)
                && StrUtil.isNotBlank(request.getProviderIdempotencyKey()))
            http.header("Idempotency-Key", request.getProviderIdempotencyKey());
        try (HttpResponse response = http.execute()) {
            String raw = response.body();
            if (response.getStatus() < 200 || response.getStatus() >= 300)
                return ProviderSubmissionFailures.httpResponse(response.getStatus(), raw, model.getModelCode());
            var root = ProviderResponseHelper.readTree(raw);
            String id = root == null ? null : root.path("id").asText();
            if (StrUtil.isBlank(id))
                return ProviderSubmissionFailures.unknownResponse(Messages.get(
                        "error.application_core.media.provider.impl.gemini_omni_video_provider_client.10"));
            return ProviderSubmitResult.builder()
                    .providerTaskId(id)
                    .rawResponse(GeminiOmniInteractionsCodec.audit(root))
                    .build();
        } catch (Exception failure) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.gemini_omni_video_provider_client.2",
                    model.getModelCode(),
                    failure.getClass().getSimpleName()));
            return ProviderSubmissionFailures.unknownResponse(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.11"));
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo model, String interactionId) {
        String url =
                ProviderEndpointUtils.buildTaskQueryUrl(model.getBaseUrl(), model.getTaskQuerySuffix(), interactionId);
        try (HttpResponse response = authenticate(HttpRequest.get(url), model).execute()) {
            if (response.getStatus() < 200 || response.getStatus() >= 300)
                return GeminiOmniInteractionsCodec.anomaly(null);
            String raw = response.body();
            try {
                return GeminiOmniInteractionsCodec.parse(raw, content -> storeVideo(model, content));
            } catch (ServiceException persistenceFailure) {
                var root = ProviderResponseHelper.readTree(raw);
                if (root != null && "completed".equals(root.path("status").asText())) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.gemini_omni_video_provider_client.3",
                            interactionId,
                            persistenceFailure.getMessage()));
                    return GeminiOmniInteractionsCodec.pendingPersistence(root);
                }
                throw persistenceFailure;
            }
        } catch (Exception failure) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.gemini_omni_video_provider_client.4",
                    interactionId,
                    failure.getClass().getSimpleName()));
            return GeminiOmniInteractionsCodec.anomaly(null);
        }
    }

    private GeminiOmniInteractionsCodec.StoredVideo storeVideo(
            AiModelConfigVo model, com.fasterxml.jackson.databind.JsonNode content) {
        if (!"video/mp4".equals(content.path("mime_type").asText()))
            throw new TrustedMediaProbe.InvalidVideoException(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.1"));
        byte[] bytes;
        if (content.path("data").isTextual()) {
            String data = content.path("data").asText();
            if (data.length() > (256L * 1024 * 1024 + 2) / 3 * 4)
                throw new TrustedMediaProbe.InvalidVideoException(
                        Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.2"));
            try {
                bytes = Base64.getDecoder().decode(data);
            } catch (IllegalArgumentException invalid) {
                throw new TrustedMediaProbe.InvalidVideoException(
                        Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.3"));
            }
        } else if (content.path("uri").asText().startsWith("gs://")) {
            bytes = readGcsVideo(model, content.path("uri").asText());
        } else {
            var downloaded = MediaBytesFetcher.fetch(content.path("uri").asText(), 256 * 1024 * 1024, 60_000);
            if (downloaded.isEmpty() || downloaded.truncated())
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.4"));
            bytes = downloaded.bytes();
        }
        TrustedMediaProbe.VideoMetadata metadata = mediaProbe.video(bytes);
        try {
            String url = OssFactory.instance()
                    .uploadSuffix(bytes, ".mp4", "video/mp4")
                    .getUrl();
            return new GeminiOmniInteractionsCodec.StoredVideo(url, metadata);
        } catch (java.io.IOException failure) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.5"));
        }
    }

    private static byte[] readGcsVideo(AiModelConfigVo model, String location) {
        if (!"array"
                        .equals(GeminiOmniInteractionsCodec.capability(model)
                                .path("interactionsResponseFormat")
                                .asText())
                || !"Authorization".equalsIgnoreCase(model.getAuthHeader())
                || !"Bearer ".equals(model.getAuthPrefix()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.6"));
        try {
            java.net.URI source = java.net.URI.create(location);
            if (source.getHost() == null
                    || source.getUserInfo() != null
                    || source.getRawQuery() != null
                    || source.getRawFragment() != null
                    || source.getPath() == null
                    || source.getPath().isBlank())
                throw new TrustedMediaProbe.InvalidVideoException(
                        Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.7"));
            String url = new java.net.URI(
                            "https",
                            null,
                            "storage.googleapis.com",
                            -1,
                            "/" + source.getHost() + source.getPath(),
                            null,
                            null)
                    .toASCIIString();
            try (HttpResponse response =
                    authenticate(HttpRequest.get(url), model).executeAsync()) {
                if (response.getStatus() != 200)
                    throw new ServiceException(Messages.get(
                            "error.application_core.media.provider.impl.gemini_omni_video_provider_client.8"));
                byte[] bytes = response.bodyStream().readNBytes(256 * 1024 * 1024 + 1);
                if (bytes.length > 256 * 1024 * 1024)
                    throw new TrustedMediaProbe.InvalidVideoException(Messages.get(
                            "error.application_core.media.provider.impl.gemini_omni_video_provider_client.2"));
                return bytes;
            }
        } catch (TrustedMediaProbe.InvalidVideoException failure) {
            throw failure;
        } catch (ServiceException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.gemini_omni_video_provider_client.8"));
        }
    }

    private static HttpRequest authenticate(HttpRequest request, AiModelConfigVo model) {
        String header = StrUtil.blankToDefault(model.getAuthHeader(), HttpConstants.HEADER_AUTHORIZATION);
        String prefix = model.getAuthPrefix() == null ? HttpConstants.AUTH_BEARER_PREFIX : model.getAuthPrefix();
        return request.header(header, prefix + model.getApiKey(), true)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON, true)
                .setFollowRedirects(false)
                .timeout(SubmitTimeoutResolver.resolveMs(model, 60_000));
    }
}
