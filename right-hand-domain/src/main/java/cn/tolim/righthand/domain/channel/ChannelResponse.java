package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ChannelResponse(String output, List<GenerationArtifact> artifacts, List<TextVector> vectors,
                              ChannelCost cost, ChannelUsage usage, Map<String, Object> metadata) {

    public ChannelResponse {
        artifacts = List.copyOf(artifacts == null ? List.of() : artifacts);
        vectors = List.copyOf(vectors == null ? List.of() : vectors);
        Validate.isTrue(output != null || !artifacts.isEmpty() || !vectors.isEmpty(),
                CommunalErrorCode.INVALID_ARGUMENT, "output");
        Validate.notNull(usage, "usage");
        metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public static ChannelResponse ofText(String output) {
        return new ChannelResponse(output, List.of(), List.of(), null, ChannelUsage.empty(), Map.of());
    }
}
