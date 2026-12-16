package com.righthand.provider.core.text;

import java.util.List;

public record TextProviderMessage(
        String role,
        String content,
        List<TextProviderToolCall> toolCalls,
        String toolCallId,
        String name) {
    public TextProviderMessage {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public TextProviderMessage(String role, String content) {
        this(role, content, List.of(), null, null);
    }
}
