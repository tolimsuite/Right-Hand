package cn.tolim.righthand.application.core.media.reference;

public interface ImageReferenceRenderStrategy {
    boolean supportsProviderCode(String providerCode);

    ImageReferenceRenderPlan render(ImageReferenceRenderContext ctx);
}
