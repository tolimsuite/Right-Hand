package cn.tolim.righthand.application.core.tokendance.provider.video;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class TokenDanceKlingTextVideoStrategy implements TokenDanceVideoProtocolStrategy {
    @Override
    public String protocol() {
        return TokenDanceProtocols.KLING_TEXT_TO_VIDEO;
    }

    @Override
    public String submitPath() {
        return TokenDanceEndpoints.KLING_TEXT_SUBMIT;
    }

    @Override
    public String queryTemplate() {
        return TokenDanceEndpoints.KLING_TEXT_QUERY;
    }

    @Override
    public TokenDanceVideoResponseMapper.Shape responseShape() {
        return TokenDanceVideoResponseMapper.Shape.KLING;
    }

    @Override
    public Map<String, Object> buildBody(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        TokenDanceVideoInputs.rejectUnknownRequestOptions(modelConfig, request, Set.of());
        TokenDanceVideoInputs inputs = TokenDanceVideoInputs.from(modelConfig, request);
        TokenDanceVideoBodySupport.require(
                StrUtil.isNotBlank(inputs.prompt),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_happy_horse_video_strategy.2"));
        TokenDanceVideoBodySupport.require(
                inputs.prompt.length() <= 2500,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.1"));
        TokenDanceVideoBodySupport.reject(
                inputs.hasReferences(),
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.14"));
        TokenDanceVideoBodySupport.reject(
                Boolean.TRUE.equals(inputs.generateAudio),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.2"));

        Map<String, Object> settings = settings(inputs);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model_name", inputs.model);
        body.put("prompt", inputs.prompt);
        body.put("settings", settings);
        Map<String, Object> options = TokenDanceVideoBodySupport.watermarkOptions(inputs);
        if (!options.isEmpty()) {
            body.put("options", options);
        }
        return body;
    }

    static Map<String, Object> settings(TokenDanceVideoInputs inputs) {
        Map<String, Object> settings = new LinkedHashMap<>();
        String resolution = TokenDanceVideoBodySupport.lowerResolution(inputs.resolution);
        if (resolution != null) {
            boolean turbo = inputs.model.toLowerCase(Locale.ROOT).contains("turbo");
            TokenDanceVideoBodySupport.require(
                    (turbo ? Set.of("720p", "1080p") : Set.of("720p", "1080p", "4k")).contains(resolution),
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));
            settings.put("resolution", resolution);
        }
        if (inputs.duration != null) {
            TokenDanceVideoBodySupport.require(
                    inputs.duration >= 3 && inputs.duration <= 15,
                    Messages.get("error.application_core.storyboard.support.storyboard_duration_resolver.2"));
        }
        TokenDanceVideoBodySupport.putIfPresent(settings, "duration", inputs.duration);
        if (StrUtil.isNotBlank(inputs.ratio)) {
            TokenDanceVideoBodySupport.require(
                    Set.of("16:9", "9:16", "1:1").contains(inputs.ratio.trim()),
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
            settings.put("aspect_ratio", inputs.ratio.trim());
        }
        return settings;
    }
}
