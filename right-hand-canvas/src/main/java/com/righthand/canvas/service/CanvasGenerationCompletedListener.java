package com.righthand.canvas.service;

import com.righthand.communal.event.ImageGenerationCompletedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Service
public class CanvasGenerationCompletedListener {
    private final CanvasService canvasService;

    public CanvasGenerationCompletedListener(CanvasService canvasService) {
        this.canvasService = canvasService;
    }

    @EventListener
    public void onImageGenerationCompleted(ImageGenerationCompletedEvent event) {
        canvasService.applyGenerationResult(event);
    }
}