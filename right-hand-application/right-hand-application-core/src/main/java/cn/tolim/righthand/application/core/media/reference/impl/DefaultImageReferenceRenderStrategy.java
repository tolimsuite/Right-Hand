package cn.tolim.righthand.application.core.media.reference.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderContext;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderPlan;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.ResolvedImageReference;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DefaultImageReferenceRenderStrategy extends AbstractImageReferenceRenderStrategy {
    @Override
    public boolean supportsProviderCode(String providerCode) {
        return false;
    }

    @Override
    public ImageReferenceRenderPlan render(ImageReferenceRenderContext ctx) {
        String prompt = stripMappingSection(ctx.getOriginalPrompt());

        List<ResolvedImageReference> refs = pickReferenceType(ctx.getReferences());
        List<String> urls = new ArrayList<>();
        for (ResolvedImageReference r : refs) {
            urls.add(r.getUrl());
        }
        List<String> limited = limitReferenceUrls(urls, ctx, "Default");

        for (ResolvedImageReference r : ctx.getReferences()) {
            prompt = replacePlaceholder(prompt, r, "图片" + r.getN());
        }
        prompt = StrUtil.trimToEmpty(stripStrayAtMarkers(prompt));

        log.info("默认参考渲染: refTotal={}, referenceUrls={}", ctx.getReferences().size(), limited.size());
        return ImageReferenceRenderPlan.of(prompt, limited);
    }
}
