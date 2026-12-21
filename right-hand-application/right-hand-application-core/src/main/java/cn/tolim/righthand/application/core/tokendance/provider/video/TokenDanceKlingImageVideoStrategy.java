package cn.tolim.righthand.application.core.tokendance.provider.video;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TokenDanceKlingImageVideoStrategy implements TokenDanceVideoProtocolStrategy {
    @Override
    public String protocol() {
        return TokenDanceProtocols.KLING_IMAGE_TO_VIDEO;
    }

    @Override
    public String submitPath() {
        return TokenDanceEndpoints.KLING_IMAGE_SUBMIT;
    }

    @Override
    public String queryTemplate() {
        return TokenDanceEndpoints.KLING_IMAGE_QUERY;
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
                StrUtil.isNotBlank(inputs.firstFrame),
                Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.18"));
        TokenDanceVideoBodySupport.require(
                StrUtil.isBlank(inputs.prompt) || inputs.prompt.length() <= 2500,
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.1"));
        TokenDanceVideoBodySupport.reject(
                TokenDanceVideoBodySupport.hasAny(
                        inputs.referenceImages, inputs.referenceVideos, inputs.referenceAudios),
                Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
        TokenDanceVideoBodySupport.reject(
                Boolean.TRUE.equals(inputs.generateAudio),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.2"));
        TokenDanceVideoBodySupport.reject(
                StrUtil.isNotBlank(inputs.lastFrame)
                        && inputs.model.toLowerCase(java.util.Locale.ROOT).contains("turbo"),
                Messages.get(
                        "error.application_core.tokendance.provider.video.token_dance_kling_image_video_strategy.3"));

        List<Map<String, Object>> contents = new ArrayList<>();
        if (StrUtil.isNotBlank(inputs.prompt)) {
            contents.add(TokenDanceVideoBodySupport.content("prompt", inputs.prompt, null, null, null));
        }
        contents.add(TokenDanceVideoBodySupport.content("first_frame", null, inputs.firstFrame, null, null));
        if (StrUtil.isNotBlank(inputs.lastFrame)) {
            contents.add(TokenDanceVideoBodySupport.content("last_frame", null, inputs.lastFrame, null, null));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model_name", inputs.model);
        body.put("contents", contents);
        body.put("settings", TokenDanceKlingTextVideoStrategy.settings(inputs));
        Map<String, Object> options = TokenDanceVideoBodySupport.watermarkOptions(inputs);
        if (!options.isEmpty()) {
            body.put("options", options);
        }
        return body;
    }
}
