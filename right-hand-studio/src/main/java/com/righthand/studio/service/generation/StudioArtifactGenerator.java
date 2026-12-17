package com.righthand.studio.service.generation;

public interface StudioArtifactGenerator {
    StudioArtifactType artifactType();

    StudioArtifactResult generate(StudioArtifactGenerationRequest request);
}
