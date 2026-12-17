package com.righthand.studio.service.work;

public record StudioWorkMetadata(
        String title,
        String description,
        String genre,
        String style,
        String aspectRatio,
        String scriptType,
        String creationMode) {
}
