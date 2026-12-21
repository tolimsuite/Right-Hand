package cn.tolim.righthand.application.core.tokendance.provider.video;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDancePayloadSupport;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class TokenDanceMinimaxVideoStrategy implements TokenDanceVideoProtocolStrategy {
    @Override
    public String protocol() {
        return TokenDanceProtocols.MINIMAX_VIDEO_GENERATION_V2;
    }

    @Override
    public String submitPath() {
        return TokenDanceEndpoints.MINIMAX_VIDEO_SUBMIT;
    }

    @Override
    public String queryTemplate() {
        return TokenDanceEndpoints.MINIMAX_VIDEO_QUERY;
    }

    @Override
    public TokenDanceVideoResponseMapper.Shape responseShape() {
        return TokenDanceVideoResponseMapper.Shape.MINIMAX;
    }

    @Override
    public Map<String, Object> buildBody(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        TokenDanceVideoInputs.rejectUnknownRequestOptions(modelConfig, request, Set.of("videoScenario", "operation"));
        TokenDanceVideoInputs inputs = TokenDanceVideoInputs.from(modelConfig, request);
        boolean fastVariant = "minimax-h3-max".equalsIgnoreCase(inputs.model);
        TokenDanceVideoBodySupport.require(
                StrUtil.isNotBlank(inputs.prompt),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_happy_horse_video_strategy.2"));
        TokenDanceVideoBodySupport.require(
                inputs.prompt.length() <= 7000,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.1"));
        TokenDanceVideoBodySupport.reject(
                Boolean.TRUE.equals(inputs.generateAudio),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.2"));
        if (StrUtil.isNotBlank(inputs.resolution)) {
            TokenDanceVideoBodySupport.require(
                    (fastVariant ? Set.of("480p", "768p") : Set.of("768p", "2k"))
                            .contains(TokenDanceVideoBodySupport.lowerResolution(inputs.resolution)),
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));
        }
        if (inputs.duration != null) {
            TokenDanceVideoBodySupport.require(
                    inputs.duration >= (fastVariant ? 5 : 4) && inputs.duration <= 15,
                    Messages.get("error.application_core.storyboard.support.storyboard_duration_resolver.2"));
        }
        if (StrUtil.isNotBlank(inputs.ratio)) {
            TokenDanceVideoBodySupport.require(
                    Set.of("adaptive", "21:9", "16:9", "4:3", "1:1", "3:4", "9:16")
                            .contains(inputs.ratio.trim().toLowerCase(Locale.ROOT)),
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
        }

        String scene = StrUtil.blankToDefault(
                        TokenDancePayloadSupport.text(inputs.options, "videoScenario", "operation"), "")
                .toLowerCase(Locale.ROOT);
        String generateMode =
                StrUtil.blankToDefault(modelConfig.getGenerateMode(), "").toLowerCase(Locale.ROOT);
        boolean listedReferenceMedia = TokenDanceVideoBodySupport.hasAny(
                inputs.referenceImages, inputs.referenceVideos, inputs.referenceAudios);
        boolean referenceMode =
                listedReferenceMedia || scene.contains("reference") || generateMode.contains("reference");
        TokenDanceVideoBodySupport.reject(
                fastVariant && referenceMode,
                Messages.get("error.application_core.tokendance.provider.video.token_dance_minimax_video_strategy.1"));
        TokenDanceVideoBodySupport.reject(
                referenceMode && StrUtil.isNotBlank(inputs.lastFrame),
                Messages.get("error.application_core.media.util.model_input_capability_validator.22"));

        List<Map<String, Object>> content = new ArrayList<>();
        content.add(TokenDanceVideoBodySupport.content("text", inputs.prompt, null, null, null));
        if (referenceMode) {
            if (StrUtil.isNotBlank(inputs.firstFrame)) {
                content.add(TokenDanceVideoBodySupport.nestedMedia("image_url", inputs.firstFrame, "reference_image"));
            }
            inputs.referenceImages.forEach(
                    url -> content.add(TokenDanceVideoBodySupport.nestedMedia("image_url", url, "reference_image")));
            inputs.referenceVideos.forEach(
                    url -> content.add(TokenDanceVideoBodySupport.nestedMedia("video_url", url, "reference_video")));
            inputs.referenceAudios.forEach(
                    url -> content.add(TokenDanceVideoBodySupport.nestedMedia("audio_url", url, "reference_audio")));
            TokenDanceVideoBodySupport.require(
                    StrUtil.isNotBlank(inputs.firstFrame)
                            || !inputs.referenceImages.isEmpty()
                            || !inputs.referenceVideos.isEmpty(),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_minimax_video_strategy.2"));
        } else {
            if (StrUtil.isNotBlank(inputs.firstFrame)) {
                content.add(TokenDanceVideoBodySupport.nestedMedia("image_url", inputs.firstFrame, "first_frame"));
            }
            if (StrUtil.isNotBlank(inputs.lastFrame)) {
                TokenDanceVideoBodySupport.require(
                        StrUtil.isNotBlank(inputs.firstFrame),
                        Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.5"));
                content.add(TokenDanceVideoBodySupport.nestedMedia("image_url", inputs.lastFrame, "last_frame"));
            }
        }

        boolean textOnly = content.size() == 1;
        if (textOnly) {
            TokenDanceVideoBodySupport.require(
                    StrUtil.isNotBlank(inputs.ratio) && !"adaptive".equalsIgnoreCase(inputs.ratio),
                    Messages.get(
                            "error.application_core.tokendance.provider.video.token_dance_minimax_video_strategy.3"));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", inputs.model);
        TokenDanceVideoBodySupport.putIfPresent(
                body, "resolution", TokenDanceVideoBodySupport.upperResolution(inputs.resolution));
        TokenDanceVideoBodySupport.putIfPresent(body, "duration", inputs.duration);
        if (textOnly || referenceMode) {
            TokenDanceVideoBodySupport.putIfPresent(body, "ratio", inputs.ratio);
        }
        body.put("content", content);
        Object watermark = inputs.options.get("aigc_watermark");
        if (watermark != null) {
            body.put("aigc_watermark", watermark);
        }
        return body;
    }
}
