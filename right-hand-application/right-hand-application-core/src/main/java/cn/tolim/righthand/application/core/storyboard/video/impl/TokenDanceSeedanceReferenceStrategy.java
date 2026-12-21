package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class TokenDanceSeedanceReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsModelConfig(AiModelConfigVo model) {
        return model != null
                && TokenDanceProtocols.isTokenDance(model.getProviderCode())
                && TokenDanceProtocols.matches(TokenDanceProtocols.SEEDANCE_GENERATIONS, model.getProtocol());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext context) {
        String capabilityCode = StrUtil.blankToDefault(context.getModelConfig().getCapabilityCode(), "")
                .trim()
                .toLowerCase();
        if ("image_to_video".equals(capabilityCode)) {
            String firstFrame = pickSingleFrame(context);
            String prompt = composePrompt(context.getVideoPrompt(), "", context.getUserInputText());
            return VideoReferencePlan.of(prompt, List.of(), firstFrame);
        }
        var references = takeRefs(context.getReferences(), context.getMaxReferenceImages());
        if (references.size() > 1 && !supportsMultiImage(context.getModelConfig())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.video.impl.token_dance_seedance_reference_strategy.1",
                    context.getModelConfig().getModelCode(),
                    references.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.video.impl.token_dance_minimax_h3_reference_strategy.1"));
        }
        var urls = references.stream().map(reference -> reference.getUrl()).toList();
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), references),
                buildReferenceLegend(references),
                context.getUserInputText());
        String firstFrame = urls.isEmpty() ? StrUtil.blankToDefault(context.getBaseImageUrl(), null) : null;
        return VideoReferencePlan.of(prompt, urls, firstFrame);
    }
}
