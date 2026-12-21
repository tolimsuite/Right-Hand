package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ViduVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    private static final Pattern AT_REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]*)\\]");

    private static final Pattern STRAY_AT_MARKER = Pattern.compile("@(?=\\S)");

    private static final char SUBJECT_TOKEN_MARK = '\u0001';

    private static final int MAX_SUBJECTS = 7;

    private static final int MAX_IMAGES_PER_SUBJECT = 3;

    private static final String CAPABILITY_SUBJECT_REFERENCE = "subjectReference";

    private static final String CAPABILITY_SCENE_RULES = "sceneRules";
    private static final String CAPABILITY_SCENE_MULTI_FRAME = "multiFrame";

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && ViduConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext ctx) {
        if (isMultiFrameModel(ctx.getModelConfig())) {
            return assembleMultiFrame(ctx);
        }
        if (isSubjectReferenceModel(ctx.getModelConfig())) {
            return assembleSubjects(ctx);
        }
        return assembleImages(ctx);
    }

    private VideoReferencePlan assembleMultiFrame(VideoReferenceContext ctx) {
        int configuredTotalMax = ctx.getMaxReferenceImages() > 0 ? ctx.getMaxReferenceImages() : 10;
        int referenceMax =
                StrUtil.isNotBlank(ctx.getBaseImageUrl()) ? Math.min(9, configuredTotalMax - 1) : configuredTotalMax;
        long validReferenceCount = ctx.getReferences().stream()
                .filter(java.util.Objects::nonNull)
                .filter(ref -> StrUtil.isNotBlank(ref.getUrl()))
                .count();
        int requestedTotal = Math.toIntExact(validReferenceCount) + (StrUtil.isNotBlank(ctx.getBaseImageUrl()) ? 1 : 0);
        if (requestedTotal > configuredTotalMax || validReferenceCount > referenceMax) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.7"));
        }
        List<ResolvedReference> picked = takeRefs(ctx.getReferences(), referenceMax);
        List<String> urls = new ArrayList<>();
        for (ResolvedReference r : picked) {
            urls.add(r.getUrl());
        }
        String firstFrame;
        List<String> keyImages;
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl())) {
            firstFrame = ctx.getBaseImageUrl();
            keyImages = new ArrayList<>(urls);
        } else if (!urls.isEmpty()) {
            firstFrame = urls.get(0);
            keyImages = new ArrayList<>(urls.subList(1, urls.size()));
        } else {
            firstFrame = null;
            keyImages = new ArrayList<>();
        }

        if (StrUtil.isBlank(firstFrame)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.5"));
        }
        if (keyImages.size() < 2) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.6"));
        }
        if (keyImages.size() > 9) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.7"));
        }

        String legend = buildReferenceLegend(picked);
        String finalPrompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), picked), legend, ctx.getUserInputText());

        Map<String, Object> extraOptions = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(keyImages)) {
            extraOptions.put(ViduConstants.OPTIONS_KEY_IMAGES_ALT, keyImages);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.1",
                StrUtil.isNotBlank(firstFrame),
                keyImages.size()));
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame, extraOptions);
    }

    private boolean isMultiFrameModel(AiModelConfigVo modelConfig) {
        if (modelConfig == null || StrUtil.isBlank(modelConfig.getCapabilityJson())) {
            return false;
        }
        try {
            JSONObject capability = JSONUtil.parseObj(modelConfig.getCapabilityJson());
            JSONObject sceneRules = capability.getJSONObject(CAPABILITY_SCENE_RULES);
            return sceneRules != null && sceneRules.containsKey(CAPABILITY_SCENE_MULTI_FRAME);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.2", e.getMessage()));
            return false;
        }
    }

    private VideoReferencePlan assembleSubjects(VideoReferenceContext ctx) {
        int effectiveMax =
                Math.min(ctx.getMaxReferenceImages() > 0 ? ctx.getMaxReferenceImages() : MAX_SUBJECTS, MAX_SUBJECTS);
        List<ResolvedReference> picked = takeRefs(ctx.getReferences(), effectiveMax);

        Map<String, List<String>> imagesBySubject = new LinkedHashMap<>();
        Map<Integer, String> subjectNameByN = new LinkedHashMap<>();
        for (ResolvedReference r : picked) {
            String subjectName = normalizeSubjectName(r.displayName(), imagesBySubject.size() + 1);
            List<String> images = imagesBySubject.computeIfAbsent(subjectName, k -> new ArrayList<>());
            if (images.size() >= MAX_IMAGES_PER_SUBJECT) {
                log.info(Messages.get(
                        "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.3",
                        subjectName,
                        MAX_IMAGES_PER_SUBJECT));
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.vidu_video_reference_strategy.1"));
            }
            images.add(r.getUrl());
            subjectNameByN.put(r.getOriginalN(), subjectName);
        }
        Map<Integer, String> droppedNameByN = new LinkedHashMap<>();
        for (ResolvedReference r : ctx.getReferences()) {
            if (r != null && !subjectNameByN.containsKey(r.getOriginalN())) {
                droppedNameByN.put(r.getOriginalN(), r.displayName());
            }
        }

        List<Map<String, Object>> subjects = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : imagesBySubject.entrySet()) {
            Map<String, Object> subject = new LinkedHashMap<>();
            subject.put(ViduConstants.JSON_SUBJECT_NAME, e.getKey());
            subject.put(ViduConstants.JSON_IMAGES, e.getValue());
            subjects.add(subject);
            urls.addAll(e.getValue());
        }

        String remapped = remapToSubjectRefs(ctx.getVideoPrompt(), subjectNameByN, droppedNameByN);
        String finalPrompt = composePrompt(remapped, null, ctx.getUserInputText());

        Map<String, Object> extraOptions = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(subjects)) {
            extraOptions.put(ViduConstants.OPTIONS_SUBJECTS, subjects);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.4",
                subjects.size(),
                urls.size(),
                droppedNameByN.keySet()));
        return VideoReferencePlan.of(finalPrompt, urls, null, extraOptions);
    }

    private VideoReferencePlan assembleImages(VideoReferenceContext ctx) {
        List<ResolvedReference> picked = takeRefs(ctx.getReferences(), ctx.getMaxReferenceImages());

        List<String> urls = new ArrayList<>();
        for (ResolvedReference r : picked) {
            urls.add(r.getUrl());
        }
        String firstFrame = null;
        if (urls.isEmpty() && StrUtil.isNotBlank(ctx.getBaseImageUrl())) {
            firstFrame = ctx.getBaseImageUrl();
            urls.add(firstFrame);
        }

        String legend = buildReferenceLegend(picked);
        String finalPrompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), picked), legend, ctx.getUserInputText());

        Map<String, Object> extraOptions = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(picked)) {
            List<String> refUrls = new ArrayList<>();
            for (ResolvedReference r : picked) {
                refUrls.add(r.getUrl());
            }
            extraOptions.put(ViduConstants.OPTIONS_KEY_IMAGES, refUrls);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.5",
                urls.size(),
                StrUtil.isNotBlank(firstFrame)));
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame, extraOptions);
    }

    private String remapToSubjectRefs(
            String prompt, Map<Integer, String> subjectNameByN, Map<Integer, String> droppedNameByN) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        Matcher matcher = AT_REF_PATTERN.matcher(prompt);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            int n = Integer.parseInt(matcher.group(1));
            String replacement;
            if (subjectNameByN.containsKey(n)) {
                replacement = SUBJECT_TOKEN_MARK + subjectNameByN.get(n) + SUBJECT_TOKEN_MARK;
            } else {
                String dropped = droppedNameByN.get(n);
                replacement = StrUtil.isNotBlank(dropped) ? dropped : matcher.group(2);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        String stripped = STRAY_AT_MARKER.matcher(sb.toString()).replaceAll("");
        StringBuilder out = new StringBuilder(stripped.length());
        boolean inSubject = false;
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if (c == SUBJECT_TOKEN_MARK) {
                if (!inSubject) {
                    out.append('@');
                }
                inSubject = !inSubject;
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    private String normalizeSubjectName(String rawName, int ordinal) {
        String name =
                StrUtil.nullToEmpty(rawName).replaceAll("[\\s@\\[\\]]+", "").trim();
        if (StrUtil.isBlank(name)) {
            return "主体" + ordinal;
        }
        return name;
    }

    private boolean isSubjectReferenceModel(AiModelConfigVo modelConfig) {
        if (modelConfig == null || StrUtil.isBlank(modelConfig.getCapabilityJson())) {
            return false;
        }
        try {
            JSONObject capability = JSONUtil.parseObj(modelConfig.getCapabilityJson());
            return Boolean.TRUE.equals(capability.getBool(CAPABILITY_SUBJECT_REFERENCE, false));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.video.impl.vidu_video_reference_strategy.6", e.getMessage()));
            return false;
        }
    }
}
