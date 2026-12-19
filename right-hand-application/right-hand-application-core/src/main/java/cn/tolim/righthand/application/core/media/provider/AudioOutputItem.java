package cn.tolim.righthand.application.core.media.provider;

import java.util.Map;
import lombok.Data;

@Data
public class AudioOutputItem {
    @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
    private String url;

    private String mediaType = "AUDIO";
    private String role = "main";
    private Integer variantIndex;
    private String upstreamArtifactId;
    private String format;
    private String contentType;
    private Long sizeBytes;
    private Long durationMs;
    private Long originalDurationMs;
    private Integer sampleRate;
    private Integer channels;
    private Boolean persisted;
    private Map<String, Object> metadata;
}
