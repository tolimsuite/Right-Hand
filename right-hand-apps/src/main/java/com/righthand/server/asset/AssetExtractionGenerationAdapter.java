package com.righthand.server.asset;

import com.righthand.asset.service.AssetExtractionGenerationPort;
import com.righthand.generation.service.ImageGenerationService;
import com.righthand.generation.service.ImageGenerationView;
import com.righthand.generation.service.SubmitImageGenerationCommand;
import com.righthand.identity.domain.LocalPrincipal;
import org.springframework.stereotype.Service;

@Service
public class AssetExtractionGenerationAdapter implements AssetExtractionGenerationPort {
    private final ImageGenerationService imageGenerationService;

    public AssetExtractionGenerationAdapter(ImageGenerationService imageGenerationService) {
        this.imageGenerationService = imageGenerationService;
    }

    @Override
    public long submitImageGeneration(LocalPrincipal actor, AssetExtractionGenerationRequest request) {
        ImageGenerationView task = imageGenerationService.submit(
                new SubmitImageGenerationCommand(
                        request.modelCode(),
                        request.prompt(),
                        request.size(),
                        request.idempotencyKey()),
                actor);
        return task.id();
    }
}
