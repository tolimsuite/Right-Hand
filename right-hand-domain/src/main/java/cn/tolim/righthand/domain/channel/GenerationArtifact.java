package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record GenerationArtifact(String uri, String mediaType, Map<String, Object> metadata) {

    public GenerationArtifact {
        Validate.notBlank(uri, "uri");
        Validate.notBlank(mediaType, "mediaType");
        metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }
}
