package com.righthand.provider.core.text;

public record TextProviderUsage(
        long promptTokens,
        long completionTokens,
        long totalTokens,
        long cachedPromptTokens,
        long reasoningTokens) {
    public TextProviderUsage(long promptTokens, long completionTokens, long totalTokens) {
        this(promptTokens, completionTokens, totalTokens, 0, 0);
    }
}
