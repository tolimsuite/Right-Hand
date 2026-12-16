package com.righthand.model.service;

public record TokenHubModelView(
        String modelId,
        String modelName,
        String displayName,
        String modelType,
        String status,
        String brand,
        String provider,
        String description,
        String suggestedCapability) {
}
