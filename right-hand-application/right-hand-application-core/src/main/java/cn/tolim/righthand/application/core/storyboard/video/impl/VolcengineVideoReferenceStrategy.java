package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VolcengineVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && VolcengineConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext ctx) {
        String capabilityCode = ctx.getModelConfig() == null
                ? null
                : StrUtil.trim(ctx.getModelConfig().getCapabilityCode());
        if ("image_to_video".equalsIgnoreCase(capabilityCode)) {
            String firstFrame = pickSingleFrame(ctx);
            String finalPrompt = composePrompt(ctx.getVideoPrompt(), null, ctx.getUserInputText());
            return VideoReferencePlan.of(finalPrompt, List.of(), firstFrame);
        }

        List<ResolvedReference> picked = takeRefs(ctx.getReferences(), ctx.getMaxReferenceImages());

        if (!supportsMultiImage(ctx.getModelConfig()) && picked.size() > 1) {
            log.info(
                    "Seedance 参考装配: 模型 {} 不支持多图参考，actual={}",
                    ctx.getModelConfig() == null ? null : ctx.getModelConfig().getModelCode(),
                    picked.size());
            throw new ServiceException("模型不支持多图");
        }

        List<String> urls = new java.util.ArrayList<>();
        for (ResolvedReference r : picked) {
            urls.add(r.getUrl());
        }

        String legend = buildReferenceLegend(picked);

        String finalPrompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), picked), legend, ctx.getUserInputText());

        String firstFrame;
        if (CollectionUtil.isEmpty(urls)) {
            firstFrame = StrUtil.isNotBlank(ctx.getBaseImageUrl()) ? ctx.getBaseImageUrl() : null;
            log.info("Seedance 参考装配: 本镜无可用参考图，按纯文/首帧处理, firstFrame={}", firstFrame != null);
        } else {
            firstFrame = null;
        }
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame);
    }
}
