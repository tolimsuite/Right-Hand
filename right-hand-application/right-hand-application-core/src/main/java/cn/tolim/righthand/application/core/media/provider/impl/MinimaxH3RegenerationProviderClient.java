package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3VideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody;
import cn.tolim.righthand.application.core.model.definition.ModelTaskRouteSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class MinimaxH3RegenerationProviderClient extends MinimaxH3VideoProviderClient {
    public static final String PROTOCOL = "minimax-h3-regeneration";
    private final RightHandMediaTaskMapper tasks;
    private final MediaUrlResolver mediaUrls;

    public MinimaxH3RegenerationProviderClient(RightHandMediaTaskMapper tasks, MediaUrlResolver mediaUrls) {
        this.tasks = tasks;
        this.mediaUrls = mediaUrls;
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return false;
    }

    public void resolveSource(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        var prepared = prepare(config, request);
        request.setDurationSeconds(prepared.seconds());
        request.setMiniMaxRegenerationInputSeconds(prepared.inputSeconds());
        request.setMiniMaxRegenerationInputImages(prepared.images());
        request.setMiniMaxRegenerationBody(prepared.body());
    }

    @Override
    public void validateRequest(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (request.getMiniMaxRegenerationInputSeconds() == null)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.1"));
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (request.getMiniMaxRegenerationBody() == null)
            throw ProviderSubmissionFailures.notSent(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.1"));
        validateBaseUrl(config);
        requireApiKey(config.getApiKey());
        try {
            var result = doPost(
                    buildSubmitUrl(config),
                    config.getApiKey(),
                    JSON.toJSONString(request.getMiniMaxRegenerationBody()));
            return parseSubmitResponse(result.statusCode(), result.body());
        } catch (RuntimeException ex) {
            return ProviderSubmissionFailures.unknownResponse(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.13"));
        }
    }

    private Prepared prepare(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (!MinimaxH3Constants.REAL_MODEL_CODE.equals(config.getRealModelCode()))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.2"));
        if (request.getUserId() == null || request.getProjectId() == null)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.3"));
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        Long localId = sourceId(options.get("sourceTaskId"));
        RightHandMediaTask source = tasks.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                .select(
                        RightHandMediaTask::getProviderTaskId,
                        RightHandMediaTask::getProviderRouteSnapshotJson,
                        RightHandMediaTask::getRequestJson,
                        RightHandMediaTask::getBillingSnapshotJson,
                        RightHandMediaTask::getOutputDurationSeconds,
                        RightHandMediaTask::getOssUrl,
                        RightHandMediaTask::getCreateTime)
                .eq(RightHandMediaTask::getId, localId)
                .eq(RightHandMediaTask::getUserId, request.getUserId())
                .eq(RightHandMediaTask::getProjectId, request.getProjectId())
                .eq(RightHandMediaTask::getProtocol, MinimaxH3Constants.PROTOCOL_VIDEO)
                .eq(RightHandMediaTask::getMediaType, "VIDEO")
                .eq(RightHandMediaTask::getStatus, "SUCCEEDED"));
        if (source == null || !ModelTaskRouteSnapshot.supports(source.getProviderRouteSnapshotJson()))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.4"));
        JSONObject route = JSON.parseObject(source.getProviderRouteSnapshotJson());
        JSONObject billing = JSON.parseObject(source.getBillingSnapshotJson());
        MediaVideoGenerateRequest original = JSON.parseObject(source.getRequestJson(), MediaVideoGenerateRequest.class);
        if (original == null
                || billing == null
                || !MinimaxH3Constants.REAL_MODEL_CODE.equals(route.getString("realModelCode"))
                || !sourceIs768p(original))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.5"));
        Integer seconds = billing.getInteger("actualDurationSeconds");
        if (seconds == null
                && source.getOutputDurationSeconds() != null
                && source.getOutputDurationSeconds() >= 4
                && source.getOutputDurationSeconds() <= 15) {
            seconds = source.getOutputDurationSeconds().intValue();
        }
        Integer inputSeconds = billing.getInteger("actualInputVideoSeconds");
        Integer images = billing.getInteger("actualInputImageCount");
        if (seconds == null
                || seconds < 4
                || seconds > 15
                || inputSeconds == null
                || inputSeconds < 0
                || images == null
                || images < 0)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.6"));

        var body = new LinkedHashMap<String, Object>();
        body.put("model", MinimaxH3Constants.REAL_MODEL_CODE);
        body.put("resolution", "2K");
        var audio = MinimaxH3VideoRequestBuilder.resolveGenerateAudio(request);
        if (audio != null) body.put("generate_audio", audio);
        if (options.get("aigc_watermark") instanceof Boolean watermark) body.put("aigc_watermark", watermark);
        Object mode = options.getOrDefault("regenerationMode", "base_video");
        if ("source_task".equals(mode)) {
            if (source.getProviderTaskId() == null
                    || !source.getProviderTaskId().matches("[0-9]{1,32}")
                    || source.getCreateTime() == null
                    || source.getCreateTime().toInstant().isBefore(Instant.now().minus(Duration.ofDays(7)))
                    || !sameRoute(config, route)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.7"));
            }
            body.put("source_task_id", source.getProviderTaskId());
        } else if ("base_video".equals(mode)) {
            if (original.getPrompt() == null || original.getPrompt().isBlank())
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.8"));
            String url = mediaUrls.toFullUrl(source.getOssUrl());
            if (url == null
                    || !url.startsWith("https://")
                    || Boolean.FALSE.equals(MinimaxH3VideoRequestBuilder.resolveGenerateAudio(original))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.9"));
            }
            var originalConfig = new AiModelConfigVo();
            originalConfig.setProviderId(route.getLong("providerId"));
            originalConfig.setBaseUrl(route.getString("baseUrl"));
            ModelTaskRouteSnapshot.restore(source.getProviderRouteSnapshotJson(), originalConfig);
            MinimaxH3VideoRequestBuilder.sanitizePrompt(originalConfig, original);
            var originalBody = ModelConfiguredRequestBody.apply(
                    originalConfig,
                    MinimaxH3VideoRequestBuilder.buildSubmissionBody(originalConfig, original),
                    original);
            if (!(originalBody.get("content") instanceof List<?> inputs) || inputs.isEmpty())
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.10"));
            List<Object> content = new ArrayList<>(inputs);
            content.add(Map.of("type", "video_url", "video_url", Map.of("url", url), "role", "base_video"));
            body.put("content", content);
        } else {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.11"));
        }
        return new Prepared(body, seconds, inputSeconds, images);
    }

    private static boolean sourceIs768p(MediaVideoGenerateRequest source) {
        var options = source.getOptions() == null ? Map.of() : source.getOptions();
        return "768P"
                .equalsIgnoreCase(
                        String.valueOf(options.getOrDefault("resolution", options.getOrDefault("size", "768P"))));
    }

    private static boolean sameRoute(AiModelConfigVo config, JSONObject route) {
        return Objects.equals(config.getProviderId(), route.getLong("providerId"))
                && Objects.equals(config.getBaseUrl(), route.getString("baseUrl"))
                && Objects.equals(config.getDedicatedConnectionRevision(), route.getLong("dedicatedConnectionRevision"))
                && Objects.equals(config.getOfficialRelayCredentialId(), route.getLong("officialRelayCredentialId"));
    }

    private static Long sourceId(Object input) {
        try {
            long sourceId = Long.parseLong(String.valueOf(input));
            if (sourceId > 0) return sourceId;
        } catch (NumberFormatException ignored) {
        }
        throw new ServiceException(
                Messages.get("error.application_core.media.provider.impl.minimax_h3_regeneration_provider_client.12"));
    }

    private record Prepared(Map<String, Object> body, int seconds, int inputSeconds, int images) {}
}
