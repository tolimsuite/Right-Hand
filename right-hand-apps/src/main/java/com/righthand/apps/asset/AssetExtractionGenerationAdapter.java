package com.righthand.apps.asset;

import com.righthand.asset.service.extraction.AssetExtractionGenerationPort;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.generation.service.task.ImageGenerationView;
import com.righthand.generation.service.task.SubmitImageGenerationCommand;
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
