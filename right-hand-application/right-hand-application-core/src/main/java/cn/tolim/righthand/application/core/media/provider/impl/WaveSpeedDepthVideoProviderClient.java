package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.application.core.media.provider.ProviderMediaAddress;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionOutcomeUnknownException;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class WaveSpeedDepthVideoProviderClient implements VideoProviderClient {
    public static final String PROTOCOL = "wavespeed:depth-anything-video";
    private static final String MODEL = "wavespeed-ai/depth-anything/video";
    private static final int TIMEOUT_MS = 30_000;

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsProviderCode(String code) {
        return "wavespeed".equalsIgnoreCase(StrUtil.trim(code));
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo model) {
        return 0;
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo model) {
        return 1;
    }

    @Override
    public boolean requiresVerifiedMetadataForQuote() {
        return true;
    }

    @Override
    public void normalizeRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        if (request == null) return;
        ReferenceVideoInput source = source(request);
        if (source == null || source.getDurationMs() == null) return;
        long seconds = (source.getDurationMs() + 999L) / 1000L;
        if (seconds >= 1 && seconds <= 600) request.setDurationSeconds((int) Math.max(3L, seconds));
    }

    @Override
    public void validateRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        validateRequestForPhase(model, request, true);
    }

    private void validateRequestForPhase(AiModelConfigVo model, MediaVideoGenerateRequest request, boolean preflight) {
        requireKey(model);
        ProviderEndpointUtils.buildSubmitUrl(model.getBaseUrl(), model.getApiSuffix());
        if (model == null || !MODEL.equals(model.getRealModelCode())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.1"));
        }
        if (request == null
                || request.getReferenceVideoRecordIds() == null
                || request.getReferenceVideoRecordIds().size() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_express_video_provider_client.2"));
        }
        if (StrUtil.isNotBlank(request.getPrompt())
                || StrUtil.isNotBlank(request.getImageUrl())
                || request.getReferenceAudios() != null
                        && !request.getReferenceAudios().isEmpty()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.2"));
        }
        ReferenceVideoInput input = source(request);
        if (input == null
                || !request.getReferenceVideoRecordIds().get(0).equals(input.getRecordId())
                || !ProviderMediaAddress.isWebAddress(input.getVideoUrl(), true, preflight)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.3"));
        }
        if (input.getDurationMs() == null || input.getDurationMs() < 1_000 || input.getDurationMs() > 600_000) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.4"));
        }
        int billableSeconds = (int) Math.max(3L, (input.getDurationMs() + 999L) / 1000L);
        if (request.getDurationSeconds() == null || request.getDurationSeconds() != billableSeconds) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.5"));
        }
        if (request.getOptions() != null) {
            Set<String> trustedKeys = Set.of("referenceVideos", "referenceVideoDurations", "referenceVideoSeconds");
            if (request.getOptions().keySet().stream().anyMatch(key -> !trustedKeys.contains(key))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.6"));
            }
            Object urls = request.getOptions().get("referenceVideos");
            if (!(urls instanceof java.util.List<?> list)
                    || list.size() != 1
                    || !input.getVideoUrl().equals(list.get(0))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.topaz_express_video_provider_client.8"));
            }
        }
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        validateRequestForPhase(model, request, false);
        String key = requireKey(model);
        String url = ProviderEndpointUtils.buildSubmitUrl(model.getBaseUrl(), model.getApiSuffix());
        try (HttpResponse response = HttpRequest.post(url)
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .body(com.alibaba.fastjson2.JSON.toJSONString(
                        Map.of("video", source(request).getVideoUrl())))
                .timeout(TIMEOUT_MS)
                .execute()) {
            if (response.getStatus() < 200 || response.getStatus() >= 300) {
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        response.getStatus(), response.body(), model.getModelCode());
            }
            JsonNode root = ProviderResponseHelper.readTree(response.body());
            if (root == null) throw new ProviderSubmissionOutcomeUnknownException();
            if (root.has("code") && root.path("code").asInt(-1) != 200) {
                int code = root.path("code").asInt(-1);
                String acceptedId = ProviderResponseHelper.readText(root, "data.id", "id");
                if (StrUtil.isBlank(acceptedId) && code >= 400 && code < 500) {
                    return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                            code, response.body(), model.getModelCode());
                }
                throw new ProviderSubmissionOutcomeUnknownException();
            }
            String taskId = ProviderResponseHelper.readText(root, root.has("data") ? "data.id" : "id");
            if (StrUtil.isBlank(taskId)) throw new ProviderSubmissionOutcomeUnknownException();
            return ProviderSubmitResult.builder()
                    .providerTaskId(taskId)
                    .rawResponse(response.body())
                    .build();
        } catch (ServiceException | ProviderSubmissionOutcomeUnknownException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.wave_speed_depth_video_provider_client.1",
                    model.getModelCode(),
                    ex.getClass().getSimpleName()));
            throw new ProviderSubmissionOutcomeUnknownException();
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo model, String taskId) {
        if (StrUtil.isBlank(taskId) || !taskId.matches("[A-Za-z0-9_-]{1,128}")) {
            return unknown(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.tencent_ci_async_media_provider_client.27"),
                    null);
        }
        try {
            String url =
                    ProviderEndpointUtils.buildTaskQueryUrl(model.getBaseUrl(), model.getTaskQuerySuffix(), taskId);
            try (HttpResponse response = HttpRequest.get(url)
                    .header("Authorization", "Bearer " + requireKey(model))
                    .timeout(TIMEOUT_MS)
                    .execute()) {
                return parseQuery(response.getStatus(), response.body(), taskId);
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.wave_speed_depth_video_provider_client.2",
                    taskId,
                    ex.getClass().getSimpleName()));
            return unknown(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        }
    }

    static ProviderTaskResult parseQuery(int httpStatus, String raw, String taskId) {
        if (httpStatus != 200)
            return unknown(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (root == null || (root.has("code") && root.path("code").asInt(-1) != 200)) {
            return unknown(
                    null,
                    Messages.get("error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.7"),
                    null);
        }
        JsonNode data = root.has("data") ? root.path("data") : root;
        String returnedModel = data.path("model").asText();
        if (!taskId.equals(data.path("id").asText())
                || (StrUtil.isNotBlank(returnedModel) && !MODEL.equals(returnedModel))) {
            return unknown(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.tencent_ci_async_media_provider_client.29"),
                    null);
        }
        String status = data.path("status").asText();
        return switch (status) {
            case "created", "processing" ->
                ProviderTaskResult.builder()
                        .status("PROCESSING")
                        .providerStatus(status)
                        .rawResponse(raw)
                        .querySuccessful(true)
                        .terminalConfirmed(false)
                        .build();
            case "completed" -> {
                JsonNode outputs = data.path("outputs");
                String resultUrl = outputs.isArray() && !outputs.isEmpty()
                        ? ProviderResponseHelper.findFirstUrl(outputs.get(0))
                        : null;
                if (StrUtil.isBlank(resultUrl) || !resultUrl.startsWith("https://")) {
                    yield unknown(
                            null,
                            Messages.get(
                                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.12"),
                            status);
                }
                yield ProviderTaskResult.builder()
                        .status("SUCCEEDED")
                        .resultUrl(resultUrl)
                        .providerStatus(status)
                        .rawResponse(raw)
                        .querySuccessful(true)
                        .terminalConfirmed(true)
                        .build();
            }
            case "failed", "cancelled", "timeout", "deleted" ->
                ProviderTaskResult.builder()
                        .status("FAILED")
                        .providerStatus(status)
                        .errorMessage(Messages.get(
                                "error.application_core.media.provider.impl.topaz_express_video_provider_client.27"))
                        .rawErrorMessage(ProviderResponseHelper.readText(data, "error"))
                        .rawResponse(raw)
                        .querySuccessful(true)
                        .terminalConfirmed(true)
                        .build();
            default ->
                unknown(
                        null,
                        Messages.get("error.application_core.media.provider.impl.dmc_h3_video_provider_client.5"),
                        status);
        };
    }

    private static ReferenceVideoInput source(MediaVideoGenerateRequest request) {
        return request.getResolvedReferenceVideos() != null
                        && request.getResolvedReferenceVideos().size() == 1
                ? request.getResolvedReferenceVideos().get(0)
                : null;
    }

    private static String requireKey(AiModelConfigVo model) {
        if (model == null || StrUtil.isBlank(model.getApiKey()))
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(Messages.get(
                    "error.application_core.media.provider.impl.wave_speed_depth_video_provider_client.8"));
        return model.getApiKey().trim();
    }

    private static ProviderTaskResult unknown(String raw, String message, String status) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .providerStatus(status)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(false)
                .terminalConfirmed(false)
                .build();
    }
}
