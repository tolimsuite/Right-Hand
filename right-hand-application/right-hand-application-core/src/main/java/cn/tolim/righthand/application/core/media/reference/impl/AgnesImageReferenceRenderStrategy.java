package cn.tolim.righthand.application.core.media.reference.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderContext;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderPlan;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.ResolvedImageReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AgnesImageReferenceRenderStrategy extends AbstractImageReferenceRenderStrategy {
    private static final String REFERENCE_NOTE_PREFIX = "参考图说明：";

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ImageReferenceRenderPlan render(ImageReferenceRenderContext ctx) {
        String prompt = stripMappingSection(ctx.getOriginalPrompt());

        List<ResolvedImageReference> refRefs = pickReferenceType(ctx.getReferences());
        List<String> allUrls = new ArrayList<>();
        for (ResolvedImageReference r : refRefs) {
            allUrls.add(r.getUrl());
        }
        List<String> limitedUrls = limitReferenceUrls(allUrls, ctx, "Agnes");
        int retainCount = limitedUrls.size();
        List<ResolvedImageReference> retained = new ArrayList<>(refRefs);

        Map<Integer, String> labelByN = buildEntityLabels(ctx.getReferences());
        for (ResolvedImageReference r : ctx.getReferences()) {
            prompt = replacePlaceholder(prompt, r, labelByN.getOrDefault(r.getN(), entityLabel(r)));
        }
        prompt = StrUtil.trimToEmpty(stripStrayAtMarkers(prompt));

        if (!retained.isEmpty()) {
            StringBuilder note = new StringBuilder("\n").append(REFERENCE_NOTE_PREFIX);
            for (int i = 0; i < retained.size(); i++) {
                if (i > 0) {
                    note.append(", ");
                }
                ResolvedImageReference r = retained.get(i);
                note.append("图").append(i + 1).append('=').append(labelByN.getOrDefault(r.getN(), entityLabel(r)));
            }
            prompt = prompt + note;
        }

        List<String> referenceUrls = new ArrayList<>();
        for (ResolvedImageReference r : retained) {
            referenceUrls.add(r.getUrl());
        }

        int descCount = ctx.getReferences().size() - retainCount;
        log.info(
                "Agnes 参考渲染: refTotal={}, 引用图={}, 描述型素材={}, referenceUrls={}",
                ctx.getReferences().size(),
                retainCount,
                descCount,
                referenceUrls.size());
        return ImageReferenceRenderPlan.of(prompt, referenceUrls);
    }
}
