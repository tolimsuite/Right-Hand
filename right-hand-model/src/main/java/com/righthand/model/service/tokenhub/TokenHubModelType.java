package com.righthand.model.service.tokenhub;

import com.righthand.support.error.ValidationException;

public enum TokenHubModelType {
    Text,
    Vision,
    Multimodal,
    Speech,
    Embedding;

    public String suggestedCapability() {
        return this == Text ? "TEXT" : null;
    }

    public static TokenHubModelType require(String value) {
        for (TokenHubModelType type : values()) {
            if (type.name().equals(value)) {
                return type;
            }
        }
        throw new ValidationException(
                "INVALID_TOKENHUB_MODEL_TYPE",
                "modelType must be one of Text, Vision, Multimodal, Speech, Embedding.");
    }
}
