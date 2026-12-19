package cn.tolim.righthand.application.core.media.reference.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderContext;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderStrategy;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.RefType;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.ResolvedImageReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class AbstractImageReferenceRenderStrategy implements ImageReferenceRenderStrategy {
    protected static final String KIND_CHARACTER = "character";
    protected static final String KIND_SCENE = "scene";
    protected static final String KIND_PROP = "prop";

    protected static final String KIND_LABEL_GENERIC = "参考图";

    private static final Pattern MAPPING_SECTION = Pattern.compile("\\n?-{2,}\\s*参考图映射\\s*-{2,}[\\s\\S]*$");

    private static final Pattern STRAY_AT_MARKER = Pattern.compile("@(?=\\S)");

    protected String mapAssetKind(String assetKind) {
        if (StrUtil.isBlank(assetKind)) {
            return KIND_LABEL_GENERIC;
        }
        switch (assetKind) {
            case KIND_CHARACTER:
                return "人物";
            case KIND_SCENE:
                return "场景";
            case KIND_PROP:
                return "道具";
            default:
                return KIND_LABEL_GENERIC;
        }
    }

    protected String displayName(ResolvedImageReference ref) {
        return StrUtil.isNotBlank(ref.getAssetName()) ? StrUtil.trim(ref.getAssetName()) : StrUtil.trim(ref.getName());
    }

    protected String entityLabel(ResolvedImageReference ref) {
        return displayName(ref) + "（" + mapAssetKind(ref.getAssetKind()) + "）";
    }

    protected String stripMappingSection(String prompt) {
        if (StrUtil.isBlank(prompt)) {
            return StrUtil.nullToEmpty(prompt);
        }
        return MAPPING_SECTION.matcher(prompt).replaceAll("");
    }

    protected String replacePlaceholder(String prompt, ResolvedImageReference ref, String replacement) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String tokenRegex = "@图片" + ref.getN() + "\\[[^\\]]*\\]";
        return prompt.replaceAll(tokenRegex, Matcher.quoteReplacement(replacement));
    }

    protected String stripStrayAtMarkers(String prompt) {
        if (StrUtil.isBlank(prompt)) {
            return StrUtil.nullToEmpty(prompt);
        }
        return STRAY_AT_MARKER.matcher(prompt).replaceAll("");
    }

    protected Map<Integer, String> buildEntityLabels(List<ResolvedImageReference> refs) {
        Map<Integer, String> out = new LinkedHashMap<>();
        if (refs == null || refs.isEmpty()) {
            return out;
        }
        Map<String, Integer> baseCount = new HashMap<>();
        for (ResolvedImageReference r : refs) {
            baseCount.merge(baseLabelKey(r), 1, Integer::sum);
        }
        for (ResolvedImageReference r : refs) {
            String kind = mapAssetKind(r.getAssetKind());
            String disp = baseCount.getOrDefault(baseLabelKey(r), 0) > 1
                    ? StrUtil.trim(StrUtil.nullToEmpty(r.getName()))
                    : displayName(r);
            out.put(r.getN(), disp + "（" + kind + "）");
        }
        return out;
    }

    private String baseLabelKey(ResolvedImageReference r) {
        return displayName(r) + "|" + mapAssetKind(r.getAssetKind());
    }

    protected List<String> limitReferenceUrls(List<String> urls, ImageReferenceRenderContext ctx, String providerTag) {
        return ReferenceImageLimiter.limit(
                urls, ctx.getModelConfig(), ctx.getFallbackMaxReferenceImages(), providerTag);
    }

    protected List<ResolvedImageReference> pickReferenceType(List<ResolvedImageReference> refs) {
        List<ResolvedImageReference> result = new ArrayList<>();
        if (CollectionUtil.isEmpty(refs)) {
            return result;
        }
        for (ResolvedImageReference r : refs) {
            if (r.getType() == RefType.REFERENCE && StrUtil.isNotBlank(r.getUrl())) {
                result.add(r);
            }
        }
        return result;
    }
}
