package com.righthand.studio.service;

import org.springframework.util.StringUtils;

public record StudioArtifactResult(String resultText, String resultJson, Long resultAssetId) {
    public StudioArtifactResult {
        if (!StringUtils.hasText(resultText) && !StringUtils.hasText(resultJson) && resultAssetId == null) {
            throw new IllegalArgumentException(
                    "A studio artifact result must include resultText, resultJson, or resultAssetId.");
        }
    }
}
