package com.righthand.studio.service.generation;

public final class StudioArtifactGenerationException extends RuntimeException {
    private final String code;

    public StudioArtifactGenerationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public StudioArtifactGenerationException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
