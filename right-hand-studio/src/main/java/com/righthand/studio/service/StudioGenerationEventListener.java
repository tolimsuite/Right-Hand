package com.righthand.studio.service;

import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.service.ImageGenerationCancelledEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Service
public class StudioGenerationEventListener {
    private final StudioGenerationService generationService;

    public StudioGenerationEventListener(StudioGenerationService generationService) {
        this.generationService = generationService;
    }

    @EventListener
    public void onImageGenerationCompleted(ImageGenerationCompletedEvent event) {
        generationService.applyImageGenerationCompleted(event);
    }

    @EventListener
    public void onImageGenerationFailed(ImageGenerationFailedEvent event) {
        generationService.applyImageGenerationFailed(event);
    }

    @EventListener
    public void onImageGenerationCancelled(ImageGenerationCancelledEvent event) {
        generationService.applyImageGenerationCancelled(event);
    }
}
