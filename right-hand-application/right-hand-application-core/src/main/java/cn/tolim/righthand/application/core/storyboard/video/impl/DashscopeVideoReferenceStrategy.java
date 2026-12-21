package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DashscopeVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null
                && (DashscopeConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim())
                        || DashscopeConstants.PROVIDER_CODE_WAN3.equalsIgnoreCase(providerCode.trim()));
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext ctx) {
        String modelCode =
                ctx.getModelConfig() == null ? null : ctx.getModelConfig().getModelCode();
        if (isWan3(ctx.getModelConfig())) {
            return assembleWan3(ctx);
        }
        if (modelCode != null && modelCode.toLowerCase().startsWith(DashscopeConstants.MODEL_HAPPYHORSE_PREFIX)) {
            return assembleHappyHorseMultiImage(ctx);
        }

        String firstFrame = pickSingleFrame(ctx);
        ResolvedReference picked = pickSingleReference(ctx);
        List<ResolvedReference> pickedRefs =
                picked == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(picked);
        String finalPrompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), pickedRefs), null, ctx.getUserInputText());
        List<String> urls = StrUtil.isNotBlank(firstFrame)
                ? java.util.Collections.singletonList(firstFrame)
                : java.util.Collections.emptyList();
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame);
    }

    private VideoReferencePlan assembleWan3(VideoReferenceContext ctx) {
        String capability = ctx.getModelConfig() == null
                ? null
                : StrUtil.trim(ctx.getModelConfig().getCapabilityCode());
        if ("text_to_video".equalsIgnoreCase(capability)) {
            String prompt =
                    composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), List.of()), null, ctx.getUserInputText());
            return VideoReferencePlan.of(prompt, List.of(), null);
        }
        if ("image_to_video".equalsIgnoreCase(capability) || "start_end_to_video".equalsIgnoreCase(capability)) {
            String firstFrame = pickSingleFrame(ctx);
            String prompt =
                    composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), List.of()), null, ctx.getUserInputText());
            return VideoReferencePlan.of(prompt, List.of(), firstFrame);
        }
        int max = officialImageLimit(ctx.getMaxReferenceImages(), DashscopeConstants.WAN3_MAX_REFERENCE_IMAGES);
        List<String> urls = new ArrayList<>();
        boolean hasBase = StrUtil.isNotBlank(ctx.getBaseImageUrl());
        if (hasBase) {
            urls.add(ctx.getBaseImageUrl().trim());
        }
        List<ResolvedReference> picked = takeUniqueRefs(ctx.getReferences(), urls, Math.max(0, max - urls.size()));
        int offset = hasBase ? 1 : 0;
        String legend = referenceLegend(picked, offset, hasBase);
        String finalPrompt = composePrompt(
                remapPromptForPicked(ctx.getVideoPrompt(), picked, offset), legend, ctx.getUserInputText());
        return VideoReferencePlan.of(finalPrompt, urls, null);
    }

    private boolean isWan3(AiModelConfigVo modelConfig) {
        String model = ModelCodeResolver.resolveUpstreamModel(modelConfig, null);
        if (StrUtil.isBlank(model)) {
            return false;
        }
        String normalized = model.trim();
        return DashscopeConstants.MODEL_WAN3.equalsIgnoreCase(normalized)
                || DashscopeConstants.MODEL_WAN3_PRIME.equalsIgnoreCase(normalized);
    }

    private VideoReferencePlan assembleHappyHorseMultiImage(VideoReferenceContext ctx) {
        int effectiveMax =
                officialImageLimit(ctx.getMaxReferenceImages(), DashscopeConstants.HAPPYHORSE_MAX_REFERENCE_IMAGES);
        List<String> urls = new ArrayList<>();
        boolean hasBase = StrUtil.isNotBlank(ctx.getBaseImageUrl());
        if (hasBase) {
            urls.add(ctx.getBaseImageUrl().trim());
        }
        List<ResolvedReference> picked =
                takeUniqueRefs(ctx.getReferences(), urls, Math.max(0, effectiveMax - urls.size()));
        if (urls.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.video.impl.dashscope_video_reference_strategy.1",
                    ctx.getModelConfig() == null ? null : ctx.getModelConfig().getModelCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.video.impl.dashscope_video_reference_strategy.1"));
        }
        Map<Integer, Integer> compactByOriginal = new HashMap<>();
        for (int i = 0; i < picked.size(); i++) {
            compactByOriginal.put(picked.get(i).getOriginalN(), i + 1 + (hasBase ? 1 : 0));
        }
        Map<Integer, String> droppedNameByN = new HashMap<>();
        for (ResolvedReference r : ctx.getReferences()) {
            if (!compactByOriginal.containsKey(r.getOriginalN())) {
                droppedNameByN.put(r.getOriginalN(), r.displayName());
            }
        }
        String remappedPrompt = remapReferences(ctx.getVideoPrompt(), compactByOriginal, droppedNameByN);
        String legend = referenceLegend(picked, hasBase ? 1 : 0, hasBase);
        String finalPrompt = composePrompt(remappedPrompt, legend, ctx.getUserInputText());
        log.info(Messages.get(
                "log.application_core.storyboard.video.impl.dashscope_video_reference_strategy.2",
                urls.size(),
                compactByOriginal,
                droppedNameByN.keySet()));
        return VideoReferencePlan.of(finalPrompt, urls, null);
    }

    private List<ResolvedReference> takeUniqueRefs(
            List<ResolvedReference> references, List<String> urls, int remaining) {
        List<ResolvedReference> picked = new ArrayList<>();
        if (references == null) {
            return picked;
        }
        for (ResolvedReference reference : references) {
            if (reference == null
                    || StrUtil.isBlank(reference.getUrl())
                    || urls.contains(reference.getUrl().trim())) {
                continue;
            }
            if (picked.size() >= remaining) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
            }
            picked.add(reference);
            urls.add(reference.getUrl().trim());
        }
        return picked;
    }

    private int officialImageLimit(int configured, int officialMaximum) {
        return configured < 0 ? officialMaximum : Math.min(configured, officialMaximum);
    }

    private String referenceLegend(List<ResolvedReference> picked, int offset, boolean hasBase) {
        String legend = buildReferenceLegend(picked, offset);
        if (!hasBase) {
            return StrUtil.blankToDefault(legend, null);
        }
        String suffix = StrUtil.isBlank(legend) ? "" : "；" + legend.substring(REFERENCE_LEGEND_PREFIX.length());
        return REFERENCE_LEGEND_PREFIX + "图片1=基础参考" + suffix;
    }

    private static final Pattern AT_REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]*)\\]");

    private String remapReferences(
            String prompt, Map<Integer, Integer> compactByOriginal, Map<Integer, String> droppedNameByN) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        Matcher m = AT_REF_PATTERN.matcher(prompt);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String replacement;
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
                continue;
            }
            String name = m.group(2);
            Integer compact = compactByOriginal.get(n);
            if (compact != null) {
                replacement = "@图片" + compact + "[" + name + "]";
            } else {
                String fallback = droppedNameByN.get(n);
                replacement = StrUtil.isNotBlank(fallback) ? fallback : (name == null ? "" : name);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
