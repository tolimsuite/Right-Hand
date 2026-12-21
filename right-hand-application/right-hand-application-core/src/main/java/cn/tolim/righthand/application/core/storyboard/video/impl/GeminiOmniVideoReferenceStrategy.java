package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.GeminiOmniInteractionsCodec;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class GeminiOmniVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsModelConfig(AiModelConfigVo model) {
        return model != null && GeminiOmniInteractionsCodec.PROTOCOL.equals(model.getProtocol());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext context) {
        String mode = StrUtil.blankToDefault(
                context.getModelConfig().getCapabilityCode(),
                context.getModelConfig().getGenerateMode());
        if ("reference_to_video".equals(mode)) return references(context);
        if ("text_to_video".equals(mode)) {
            if (StrUtil.isNotBlank(context.getBaseImageUrl())
                    || !context.getReferences().isEmpty())
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.video.impl.gemini_omni_video_reference_strategy.1"));
            return VideoReferencePlan.of(
                    composePrompt(context.getVideoPrompt(), null, context.getUserInputText()), List.of(), null);
        }
        String first = pickSingleFrame(context);
        if (StrUtil.isBlank(first))
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.video.impl.gemini_omni_video_reference_strategy.2"));
        ResolvedReference reference = pickSingleReference(context);
        List<ResolvedReference> selected = reference == null ? List.of() : List.of(reference);
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), selected), null, context.getUserInputText());
        if ("image_to_video".equals(mode)) return VideoReferencePlan.of(prompt, List.of(first), first);
        if ("start_end_to_video".equals(mode) && StrUtil.isNotBlank(context.getLastFrameImageUrl()))
            return VideoReferencePlan.of(
                    prompt,
                    List.of(first, context.getLastFrameImageUrl()),
                    first,
                    Map.of("lastFrameImageUrl", context.getLastFrameImageUrl()));
        throw new ServiceException(
                Messages.get("error.application_core.storyboard.video.impl.gemini_omni_video_reference_strategy.3"));
    }

    private VideoReferencePlan references(VideoReferenceContext context) {
        List<String> urls = new ArrayList<>();
        boolean base = StrUtil.isNotBlank(context.getBaseImageUrl());
        if (base) urls.add(context.getBaseImageUrl());
        List<ResolvedReference> selected = new ArrayList<>();
        for (ResolvedReference reference : context.getReferences()) {
            if (reference != null && StrUtil.isNotBlank(reference.getUrl()) && !urls.contains(reference.getUrl())) {
                selected.add(reference);
                urls.add(reference.getUrl());
            }
        }
        if (urls.size() > context.getMaxReferenceImages())
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.video.impl.gemini_omni_video_reference_strategy.4"));
        int offset = base ? 1 : 0;
        String legend = buildReferenceLegend(selected, offset);
        if (base)
            legend = REFERENCE_LEGEND_PREFIX + "图片1=基础参考"
                    + (StrUtil.isBlank(legend) ? "" : "，" + legend.substring(REFERENCE_LEGEND_PREFIX.length()));
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), selected, offset), legend, context.getUserInputText());
        return VideoReferencePlan.of(prompt, urls, null, Map.of("referenceImages", urls));
    }
}
