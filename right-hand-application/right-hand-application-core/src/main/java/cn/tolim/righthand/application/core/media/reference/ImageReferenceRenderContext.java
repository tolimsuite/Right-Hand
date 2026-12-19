package cn.tolim.righthand.application.core.media.reference;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.ResolvedImageReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ImageReferenceRenderContext {
    private final String originalPrompt;

    private final List<ResolvedImageReference> references;

    private final AiModelConfigVo modelConfig;

    private final int fallbackMaxReferenceImages;

    public ImageReferenceRenderContext(
            String originalPrompt,
            List<ResolvedImageReference> references,
            AiModelConfigVo modelConfig,
            int fallbackMaxReferenceImages) {
        this.originalPrompt = originalPrompt;
        this.references = references == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(references));
        this.modelConfig = modelConfig;
        this.fallbackMaxReferenceImages = fallbackMaxReferenceImages;
    }

    public String getOriginalPrompt() {
        return originalPrompt;
    }

    public List<ResolvedImageReference> getReferences() {
        return references;
    }

    public AiModelConfigVo getModelConfig() {
        return modelConfig;
    }

    public int getFallbackMaxReferenceImages() {
        return fallbackMaxReferenceImages;
    }

    public String getProviderCode() {
        return modelConfig == null ? null : modelConfig.getProviderCode();
    }
}
