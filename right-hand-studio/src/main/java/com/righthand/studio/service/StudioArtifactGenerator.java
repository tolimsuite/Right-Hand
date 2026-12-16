package com.righthand.studio.service;

public interface StudioArtifactGenerator {
    StudioArtifactType artifactType();

    StudioArtifactResult generate(StudioArtifactGenerationRequest request);
}
