package com.righthand.provider.core.text;

import java.util.List;

public record TextProviderResult(
        String content,
        String reasoningContent,
        List<TextProviderToolCall> toolCalls,
        TextProviderUsage usage) {
    public TextProviderResult {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public TextProviderResult(String content) {
        this(content, null, List.of(), null);
    }
}
