package com.righthand.asset.service.asset;

import java.time.Instant;
import java.util.List;

public record AssetView(
        long id,
        long ownerUserId,
        String kind,
        String url,
        Long sourceTaskId,
        Instant createdAt,
        String contentType,
        Long sizeBytes,
        String sha256,
        String sourceUrl,
        boolean hasLocalContent,
        Long categoryId,
        String categoryName,
        List<String> tags,
        String originalFileName,
        String description,
        Instant updatedAt,
        String source) {
    public AssetView {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
