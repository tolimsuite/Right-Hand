package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class KlingVideoReferenceStrategy extends AbstractVideoReferenceStrategy {

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(providerCode));
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext context) {
        String scenario = scenario(context.getModelConfig());
        if (KlingConstants.SCENARIO_OMNI_REFERENCE.equals(scenario)) {
            return assembleReference(context);
        }
        if (KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)
                || KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)) {
            return assembleVideoSource(context);
        }
        if (KlingConstants.SCENARIO_OMNI_T2V.equals(scenario)) {
            String prompt = composePrompt(
                    remapPromptForPicked(context.getVideoPrompt(), List.of()), null, context.getUserInputText());
            return VideoReferencePlan.of(prompt, List.of(), null);
        }
        return assembleSingleFrame(context);
    }

    private VideoReferencePlan assembleSingleFrame(VideoReferenceContext context) {
        ResolvedReference picked = pickSingleReference(context);
        List<ResolvedReference> pickedRefs = picked == null ? List.of() : List.of(picked);
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), pickedRefs),
                buildReferenceLegend(pickedRefs),
                context.getUserInputText());
        String firstFrame = pickSingleFrame(context);
        return VideoReferencePlan.of(prompt, List.of(), firstFrame);
    }

    private VideoReferencePlan assembleReference(VideoReferenceContext context) {
        int firstFrameSlots = StrUtil.isNotBlank(context.getBaseImageUrl()) ? 1 : 0;
        int referenceLimit = Math.max(0, context.getMaxReferenceImages() - firstFrameSlots);
        List<ResolvedReference> picked = takeRefs(context.getReferences(), referenceLimit);
        List<String> urls = new ArrayList<>();
        for (ResolvedReference reference : picked) {
            urls.add(reference.getUrl());
        }
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), picked),
                buildReferenceLegend(picked),
                context.getUserInputText());
        Map<String, Object> options = new LinkedHashMap<>();
        if (!urls.isEmpty()) {
            options.put("referenceImages", urls);
        }
        return VideoReferencePlan.of(prompt, urls, context.getBaseImageUrl(), options);
    }

    private VideoReferencePlan assembleVideoSource(VideoReferenceContext context) {
        List<ResolvedReference> references = new ArrayList<>(context.getReferences());
        LinkedHashSet<String> dispatched = new LinkedHashSet<>();
        for (ResolvedReference reference : references) {
            if (reference != null && StrUtil.isNotBlank(reference.getUrl())) {
                dispatched.add(reference.getUrl().trim());
            }
        }
        if (StrUtil.isNotBlank(context.getBaseImageUrl())) {
            dispatched.add(context.getBaseImageUrl().trim());
        }
        List<String> urls = new ArrayList<>(dispatched);
        if (context.getMaxReferenceImages() >= 0 && urls.size() > context.getMaxReferenceImages()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
        }
        String prompt = composePrompt(
                remapPromptForPicked(context.getVideoPrompt(), references),
                buildReferenceLegend(references),
                context.getUserInputText());
        Map<String, Object> options = new LinkedHashMap<>();
        if (!urls.isEmpty()) {
            options.put("referenceImages", urls);
        }
        return VideoReferencePlan.of(prompt, urls, null, options);
    }

    private String scenario(AiModelConfigVo config) {
        if (config == null || StrUtil.isBlank(config.getCapabilityJson())) {
            return "";
        }
        try {
            return JSONUtil.parseObj(config.getCapabilityJson()).getStr("klingScenario", "");
        } catch (Exception ex) {
            return "";
        }
    }
}
