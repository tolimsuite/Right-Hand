package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.DmcH3VideoRequestBuilder;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class DmcH3VideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    private static final Pattern IMAGE_REFERENCE = Pattern.compile("@图片(\\d+)\\[([^\\]]*)\\]");

    @Override
    public boolean supportsModelConfig(AiModelConfigVo model) {
        return model != null
                && (cn.tolim.righthand.application.core.relay.OfficialRelayVideoClient.isH3(model)
                        || DmcH3VideoRequestBuilder.PROTOCOL.equalsIgnoreCase(StrUtil.trim(model.getProtocol())));
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext context) {
        AiModelConfigVo model = context.getModelConfig();
        String capability = model == null ? null : model.getCapabilityCode();
        List<ResolvedReference> references = takeRefs(context.getReferences(), -1);
        String base = StrUtil.trimToNull(context.getBaseImageUrl());
        String last = StrUtil.trimToNull(context.getLastFrameImageUrl());
        return switch (capability == null ? "" : capability) {
            case "text_to_video" -> {
                if (base != null || last != null || !references.isEmpty())
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.9"));
                yield VideoReferencePlan.of(prompt(context, Map.of()), List.of(), null);
            }
            case "image_to_video", "last_frame_to_video" -> {
                Map<String, Integer> images = imageIndexes(base, references);
                if (last != null || images.size() != 1)
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.video.impl.dmc_h3_video_reference_strategy.1"));
                yield VideoReferencePlan.of(
                        prompt(context, referenceIndexes(references, images)),
                        List.of(),
                        images.keySet().iterator().next());
            }
            case "start_end_to_video" -> {
                if (base == null || last == null || !references.isEmpty())
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.video.impl.dmc_h3_video_reference_strategy.2"));
                yield VideoReferencePlan.of(prompt(context, Map.of()), List.of(), base);
            }
            case "reference_to_video" -> {
                if (last != null)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.13"));
                Map<String, Integer> images = imageIndexes(base, references);
                if (context.getMaxReferenceImages() >= 0 && images.size() > context.getMaxReferenceImages())
                    throw new ServiceException(
                            Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.11"));
                yield VideoReferencePlan.of(
                        prompt(context, referenceIndexes(references, images)), new ArrayList<>(images.keySet()), null);
            }
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.agnes_video_reference_strategy.1"));
        };
    }

    private Map<String, Integer> imageIndexes(String base, List<ResolvedReference> references) {
        Map<String, Integer> indexes = new LinkedHashMap<>();
        if (base != null) indexes.put(base, 1);
        for (ResolvedReference reference : references)
            indexes.computeIfAbsent(reference.getUrl(), unused -> indexes.size() + 1);
        return indexes;
    }

    private Map<Integer, Integer> referenceIndexes(List<ResolvedReference> references, Map<String, Integer> images) {
        Map<Integer, Integer> indexes = new LinkedHashMap<>();
        for (ResolvedReference reference : references)
            indexes.put(reference.getOriginalN(), images.get(reference.getUrl()));
        return indexes;
    }

    private String prompt(VideoReferenceContext context, Map<Integer, Integer> indexes) {
        Matcher matcher = IMAGE_REFERENCE.matcher(StrUtil.nullToEmpty(context.getVideoPrompt()));
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int original;
            try {
                original = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException exception) {
                throw new ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.dmc_h3_video_reference_strategy.3"));
            }
            Integer compact = indexes.get(original);
            if (compact == null)
                throw new ServiceException(
                        Messages.get("error.application_core.storyboard.video.impl.dmc_h3_video_reference_strategy.3"));
            matcher.appendReplacement(
                    rewritten, Matcher.quoteReplacement("@图片" + compact + "[" + matcher.group(2) + "]"));
        }
        matcher.appendTail(rewritten);
        return composePrompt(rewritten.toString(), null, context.getUserInputText());
    }
}
