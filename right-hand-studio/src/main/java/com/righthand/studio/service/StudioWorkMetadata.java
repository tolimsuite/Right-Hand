package com.righthand.studio.service;

public record StudioWorkMetadata(
        String title,
        String description,
        String genre,
        String style,
        String aspectRatio,
        String scriptType,
        String creationMode) {
}
