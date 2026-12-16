package com.righthand.canvas.service;

public record CanvasMutation(
        MutationAction action,
        String objectId,
        String objectType,
        CanvasObjectContent content) {
}
