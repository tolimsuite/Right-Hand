package com.righthand.provider.core.speech;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record SpeechTranscriptionResult(
        String text,
        List<SpeechTranscriptionSegment> segments,
        Map<String, Object> usage,
        Map<String, Object> metadata) {
    public SpeechTranscriptionResult {
        text = text == null ? "" : text;
        segments = segments == null ? List.of() : List.copyOf(segments);
        usage = usage == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(usage));
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public SpeechTranscriptionResult(String text) {
        this(text, List.of(), Map.of(), Map.of());
    }
}
