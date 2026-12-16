package com.righthand.provider.core.text;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record TextProviderTool(String name, String description, Map<String, Object> parameters) {
    public TextProviderTool {
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
