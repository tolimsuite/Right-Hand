package com.righthand.asset.service.extraction;

import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AssetExtractionGenerationListener {
    private final AssetExtractionService extractionService;

    public AssetExtractionGenerationListener(AssetExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @EventListener
    public void onImageGenerationCompleted(ImageGenerationCompletedEvent event) {
        extractionService.recordGenerationCompleted(event.taskId(), event.assetId());
    }

    @EventListener
    public void onImageGenerationFailed(ImageGenerationFailedEvent event) {
        extractionService.recordGenerationFailed(event.taskId(), event.errorCode());
    }
}
