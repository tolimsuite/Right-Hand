package com.righthand.studio.service.generation;

import com.righthand.support.error.ValidationException;

public enum StudioArtifactType {
    TEXT,
    IMAGE,
    VIDEO,
    AUDIO,
    COMPOSITE;

    public static StudioArtifactType parse(String value) {
        if (value == null) {
            throw invalidArtifactType();
        }
        try {
            return StudioArtifactType.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw invalidArtifactType();
        }
    }

    private static ValidationException invalidArtifactType() {
        return new ValidationException(
                "INVALID_STUDIO_ARTIFACT_TYPE",
                "artifactType must be one of TEXT, IMAGE, VIDEO, AUDIO, or COMPOSITE.");
    }
}
