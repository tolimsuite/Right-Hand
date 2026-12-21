package cn.tolim.righthand.application.core.storyboard.video;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractVideoReferenceStrategy implements VideoReferenceStrategy {
    protected static final String REFERENCE_LEGEND_PREFIX = "参考图说明：";

    private static final Pattern AT_REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]*)\\]");

    protected List<ResolvedReference> takeRefs(List<ResolvedReference> refs, int max) {
        List<ResolvedReference> out = new ArrayList<>();
        if (CollectionUtil.isEmpty(refs)) {
            return out;
        }
        for (ResolvedReference r : refs) {
            if (r != null && StrUtil.isNotBlank(r.getUrl())) {
                out.add(r);
            }
        }
        if (max >= 0 && out.size() > max) {
            log.info(Messages.get(
                    "log.application_core.storyboard.video.abstract_video_reference_strategy.1", max, out.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
        }
        return out;
    }

    protected String buildReferenceLegend(List<ResolvedReference> refs) {
        return buildReferenceLegend(refs, 0);
    }

    protected String buildReferenceLegend(List<ResolvedReference> refs, int indexOffset) {
        if (CollectionUtil.isEmpty(refs)) {
            return "";
        }
        StringBuilder sb = new StringBuilder(REFERENCE_LEGEND_PREFIX);
        for (int i = 0; i < refs.size(); i++) {
            ResolvedReference r = refs.get(i);
            if (i > 0) {
                sb.append("，");
            }
            sb.append("图片")
                    .append(indexOffset + i + 1)
                    .append('=')
                    .append(r.displayName())
                    .append('（')
                    .append(r.typeLabel())
                    .append('）');
        }
        return sb.toString();
    }

    protected String composePrompt(String videoPrompt, String legend, String userInputText) {
        StringBuilder sb = new StringBuilder(StrUtil.nullToEmpty(videoPrompt));
        if (StrUtil.isNotBlank(legend)) {
            sb.append('\n').append(legend);
        }
        if (StrUtil.isNotBlank(userInputText)) {
            sb.append('\n').append("用户补充：").append(userInputText);
        }
        return sb.toString();
    }

    protected String remapPromptForPicked(String prompt, List<ResolvedReference> picked) {
        return remapPromptForPicked(prompt, picked, 0);
    }

    protected String remapPromptForPicked(String prompt, List<ResolvedReference> picked, int indexOffset) {
        Map<Integer, Integer> compactByOriginal = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(picked)) {
            for (int i = 0; i < picked.size(); i++) {
                compactByOriginal.put(picked.get(i).getOriginalN(), indexOffset + i + 1);
            }
        }
        return remapPromptForIndexes(prompt, compactByOriginal);
    }

    protected String remapPromptForIndexes(String prompt, Map<Integer, Integer> compactByOriginal) {
        Matcher matcher = AT_REF_PATTERN.matcher(StrUtil.nullToEmpty(prompt));
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int originalN;
            try {
                originalN = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                matcher.appendReplacement(rewritten, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            Integer compactN = compactByOriginal.get(originalN);
            String name = StrUtil.trimToEmpty(matcher.group(2));
            String replacement = Objects.nonNull(compactN) ? "@图片" + compactN + "[" + name + "]" : name;
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    protected ResolvedReference pickSingleReference(VideoReferenceContext ctx) {
        validateSingleFrameInputs(ctx);
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl()) || CollectionUtil.isEmpty(ctx.getReferences())) {
            return null;
        }
        for (ResolvedReference reference : ctx.getReferences()) {
            if (reference != null && reference.isCharacter() && StrUtil.isNotBlank(reference.getUrl())) {
                return reference;
            }
        }
        for (ResolvedReference reference : ctx.getReferences()) {
            if (reference != null && StrUtil.isNotBlank(reference.getUrl())) {
                return reference;
            }
        }
        return null;
    }

    protected String pickSingleFrame(VideoReferenceContext ctx) {
        validateSingleFrameInputs(ctx);
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl())) {
            return ctx.getBaseImageUrl();
        }
        ResolvedReference reference = pickSingleReference(ctx);
        return Objects.isNull(reference) ? null : reference.getUrl();
    }

    private void validateSingleFrameInputs(VideoReferenceContext ctx) {
        Map<String, Boolean> images = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(ctx.getBaseImageUrl()))
            images.put(ctx.getBaseImageUrl().trim(), true);
        if (ctx.getReferences() != null) {
            for (ResolvedReference reference : ctx.getReferences()) {
                if (reference != null && StrUtil.isNotBlank(reference.getUrl())) {
                    images.put(reference.getUrl().trim(), true);
                }
            }
        }
        if (images.size() > 1) {
            log.info(Messages.get(
                    "log.application_core.storyboard.video.abstract_video_reference_strategy.2", images.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
        }
    }
}
