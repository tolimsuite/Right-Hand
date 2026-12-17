package com.righthand.studio.service.generation;

public enum StudioGenerationJobStatus {
    PENDING,
    PROCESSING,
    SUCCEEDED,
    FAILED,
    CANCELLED;

    public static boolean isTerminal(String value) {
        return SUCCEEDED.name().equals(value)
                || FAILED.name().equals(value)
                || CANCELLED.name().equals(value);
    }
}
