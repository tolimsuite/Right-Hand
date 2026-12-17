package com.righthand.asset.service.extraction;

import com.righthand.identity.domain.LocalPrincipal;

public interface AssetExtractionGenerationPort {
    long submitImageGeneration(LocalPrincipal actor, AssetExtractionGenerationRequest request);

    record AssetExtractionGenerationRequest(
            String modelCode, String prompt, String size, String idempotencyKey) {
    }
}
