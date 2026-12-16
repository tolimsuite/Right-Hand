package com.righthand.provider.core.speech;

public record SpeechTranscriptionSegment(long beginMs, long endMs, String text) {
    public SpeechTranscriptionSegment {
        text = text == null ? "" : text;
    }
}
