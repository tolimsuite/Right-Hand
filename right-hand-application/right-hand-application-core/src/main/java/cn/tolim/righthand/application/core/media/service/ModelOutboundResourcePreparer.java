package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModelOutboundResourcePreparer {
    private final ManagedTextImageService managedImages;
    private final ModelResourceUrlSigner signer;

    public void prepare(AiModelConfigVo config, MediaImageGenerateRequest request) {
        prepare(
                config,
                request,
                cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery.URL);
    }

    protected java.util.Map<
                    String,
                    java.util.function.Supplier<
                            cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.BinaryImage>>
            authorizedImageLoaders(MediaImageGenerateRequest request) {
        java.util.Map<
                        String,
                        java.util.function.Supplier<
                                cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.BinaryImage>>
                loaders = new java.util.LinkedHashMap<>();
        if (request.getManagedReferenceImages() != null)
            request.getManagedReferenceImages()
                    .forEach((url, reference) -> loaders.put(
                            url,
                            () -> cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.decodeBinary(
                                    managedImages
                                            .resolve(request.getUserId(), reference)
                                            .bytes(),
                                    "图片素材")));
        if (request.getStoredReferenceImages() != null) {
            var slots = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.slots(request)
                    .values();
            for (String locator : request.getStoredReferenceImages()) {
                if (!slots.contains(locator)) throw new IllegalArgumentException("IMAGE_STORAGE_REFERENCE_INVALID");
                loaders.putIfAbsent(
                        locator,
                        () ->
                                cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport
                                        .readStoredReference(locator));
            }
        }
        return loaders;
    }

    public void prepare(
            AiModelConfigVo config,
            MediaImageGenerateRequest request,
            cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery delivery) {
        if (request == null) return;
        var scope = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.current();
        if (scope != null) {
            scope.register(request, authorizedImageLoaders(request));
            scope.verifyRegistered();
        } else {
            cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.verifyAuthorizedAssets(request);
        }
        var before = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.slots(request);
        if (delivery == cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery.URL)
            signer.sign(request);
        var after = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.slots(request);
        if (scope != null) scope.bindDelivery(before, after);
        if (delivery == cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery.INLINE
                && cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                        config))
            cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.verifyInputs(
                    new java.util.ArrayList<>(after.values()));
        else if (delivery != cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery.URL)
            for (String value : after.values())
                cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.read(value, "参考图");
        if (delivery == cn.tolim.righthand.application.core.media.provider.ImageProviderClient.InputDelivery.URL)
            for (String value : after.values()) {
                if (value.startsWith("data:image/")) continue;
                try {
                    var uri = java.net.URI.create(value);
                    if (uri.getScheme() == null
                            || !java.util.Set.of("http", "https").contains(uri.getScheme())
                            || uri.getHost() == null) throw new IllegalArgumentException();
                } catch (IllegalArgumentException invalid) {
                    throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                            Messages.get("error.application_core.media.service.model_outbound_resource_preparer.1"));
                }
            }
    }

    public void prepare(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (config == null || !"tencent_ci_media".equalsIgnoreCase(config.getProviderCode())) {
            signer.sign(request);
        }
    }

    public void prepare(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        signer.sign(request);
    }

    public void prepare(AiModelConfigVo config, MediaTextGenerateRequest request) {
        signer.sign(request);
    }
}
