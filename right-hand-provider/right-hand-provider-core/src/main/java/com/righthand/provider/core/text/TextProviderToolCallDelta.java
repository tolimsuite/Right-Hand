package com.righthand.provider.core.text;

public record TextProviderToolCallDelta(
        int index, String id, String type, String name, String argumentsDelta) {
}
