package com.righthand.provider.core.speech;

import java.time.Duration;

public final class SpeechTranscriptionException extends RuntimeException {
    private final String code;
    private final boolean retryable;
    private final Duration retryAfter;

    public SpeechTranscriptionException(String code, String message) {
        this(code, message, null, false, null);
    }

    public SpeechTranscriptionException(String code, String message, Throwable cause) {
        this(code, message, cause, false, null);
    }

    public SpeechTranscriptionException(String code, String message, boolean retryable) {
        this(code, message, null, retryable, null);
    }

    public SpeechTranscriptionException(
            String code, String message, Throwable cause, boolean retryable) {
        this(code, message, cause, retryable, null);
    }

    public SpeechTranscriptionException(
            String code, String message, Throwable cause, boolean retryable, Duration retryAfter) {
        super(message, cause);
        this.code = code;
        this.retryable = retryable;
        this.retryAfter = retryAfter;
    }

    public String code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
