package com.righthand.provider.core.text;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record TextProviderOptions(
        List<TextProviderTool> tools,
        String toolChoice,
        Boolean parallelToolCalls,
        Double temperature,
        Double topP,
        Integer maxTokens,
        Double presencePenalty,
        Double frequencyPenalty,
        Long seed,
        String reasoningEffort,
        Map<String, Object> extraParameters) {
    public static final TextProviderOptions EMPTY = new TextProviderOptions(
            List.of(), null, null, null, null, null, null, null, null, null, Map.of());

    public TextProviderOptions {
        tools = tools == null ? List.of() : List.copyOf(tools);
        extraParameters = extraParameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(extraParameters));
    }

    public TextProviderOptions withMaxTokens(Integer value) {
        return new TextProviderOptions(
                tools, toolChoice, parallelToolCalls, temperature, topP, value, presencePenalty,
                frequencyPenalty, seed, reasoningEffort, extraParameters);
    }
}
