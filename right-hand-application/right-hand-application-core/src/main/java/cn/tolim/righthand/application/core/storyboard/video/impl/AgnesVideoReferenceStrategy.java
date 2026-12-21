package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class AgnesVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext ctx) {
        String scene = resolveScene(ctx);
        return switch (scene) {
            case "text_to_video" -> assembleText(ctx);
            case "image_to_video" -> assembleFirstFrame(ctx);
            case "start_end_to_video" -> assembleStartEnd(ctx);
            case "reference_to_video" -> assembleReference(ctx);
            default ->
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.1"));
        };
    }

    private VideoReferencePlan assembleText(VideoReferenceContext ctx) {
        String prompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), List.of()), null, ctx.getUserInputText());
        return VideoReferencePlan.of(prompt, List.of(), null);
    }

    private VideoReferencePlan assembleFirstFrame(VideoReferenceContext ctx) {
        ResolvedReference picked = StrUtil.isNotBlank(ctx.getBaseImageUrl()) ? null : pickSingleReference(ctx);
        String firstFrame = StrUtil.isNotBlank(ctx.getBaseImageUrl())
                ? ctx.getBaseImageUrl()
                : picked == null ? null : picked.getUrl();
        List<ResolvedReference> promptRefs = picked == null ? List.of() : List.of(picked);
        String prompt = composePrompt(
                remapPromptForPicked(ctx.getVideoPrompt(), promptRefs),
                buildReferenceLegend(promptRefs),
                ctx.getUserInputText());
        return VideoReferencePlan.of(prompt, List.of(), firstFrame);
    }

    private VideoReferencePlan assembleStartEnd(VideoReferenceContext ctx) {
        List<ResolvedReference> available = validReferences(ctx);
        int requestedCount = available.size()
                + (StrUtil.isNotBlank(ctx.getBaseImageUrl()) ? 1 : 0)
                + (StrUtil.isNotBlank(ctx.getLastFrameImageUrl()) ? 1 : 0);
        if (requestedCount > 2) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.2"));
        }
        String firstFrame;
        String lastFrame;
        List<ResolvedReference> picked;
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl())) {
            if (StrUtil.isNotBlank(ctx.getLastFrameImageUrl())) {
                firstFrame = ctx.getBaseImageUrl();
                lastFrame = ctx.getLastFrameImageUrl();
                picked = List.of();
            } else if (available.isEmpty()) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.3"));
            } else {
                firstFrame = ctx.getBaseImageUrl();
                lastFrame = available.get(0).getUrl();
                picked = List.of(available.get(0));
            }
        } else if (StrUtil.isNotBlank(ctx.getLastFrameImageUrl())) {
            if (available.size() != 1) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.4"));
            }
            firstFrame = available.get(0).getUrl();
            lastFrame = ctx.getLastFrameImageUrl();
            picked = List.of(available.get(0));
        } else {
            if (available.size() < 2) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.4"));
            }
            firstFrame = available.get(0).getUrl();
            lastFrame = available.get(1).getUrl();
            picked = List.of(available.get(0), available.get(1));
        }
        if (firstFrame.equals(lastFrame)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.5"));
        }
        String prompt = composePrompt(
                remapPromptForPicked(ctx.getVideoPrompt(), picked),
                buildReferenceLegend(picked),
                ctx.getUserInputText());
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("lastFrameImageUrl", lastFrame);
        return VideoReferencePlan.of(prompt, List.of(), firstFrame, options);
    }

    private VideoReferencePlan assembleReference(VideoReferenceContext ctx) {
        int max = ctx.getMaxReferenceImages();
        List<ResolvedReference> available = validReferences(ctx);
        List<String> urls = new ArrayList<>();
        List<ResolvedReference> legendRefs = new ArrayList<>();
        Map<Integer, Integer> actualIndexes = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl())) {
            urls.add(ctx.getBaseImageUrl());
            legendRefs.add(new ResolvedReference(0, "垫图", "垫图", null, false, ctx.getBaseImageUrl()));
        }
        for (ResolvedReference reference : available) {
            if (!urls.contains(reference.getUrl())) {
                urls.add(reference.getUrl());
                legendRefs.add(reference);
            }
            actualIndexes.put(reference.getOriginalN(), urls.indexOf(reference.getUrl()) + 1);
        }
        if (max >= 0 && urls.size() > max) {
            throw new cn.tolim.righthand.support.exception.ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
        }
        String prompt = composePrompt(
                remapPromptForIndexes(ctx.getVideoPrompt(), actualIndexes),
                buildReferenceLegend(legendRefs),
                ctx.getUserInputText());
        return VideoReferencePlan.of(prompt, urls, null);
    }

    private List<ResolvedReference> validReferences(VideoReferenceContext ctx) {
        List<ResolvedReference> result = new ArrayList<>();
        for (ResolvedReference reference : ctx.getReferences()) {
            if (reference != null && StrUtil.isNotBlank(reference.getUrl())) {
                result.add(reference);
            }
        }
        return result;
    }

    private String resolveScene(VideoReferenceContext ctx) {
        if (ctx.getModelConfig() == null) {
            return "image_to_video";
        }
        String scene = StrUtil.blankToDefault(
                ctx.getModelConfig().getCapabilityCode(), ctx.getModelConfig().getGenerateMode());
        if (StrUtil.isBlank(scene)) {
            return "image_to_video";
        }
        return scene.trim().toLowerCase(Locale.ROOT);
    }
}
