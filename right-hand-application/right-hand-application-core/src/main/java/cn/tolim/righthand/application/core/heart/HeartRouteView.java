package cn.tolim.righthand.application.core.heart;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import lombok.Data;

@Data
public class HeartRouteView {
    private String routeKey;

    private String provider;

    private String vendor;

    private String harnessProduct;

    private String modelName;

    private String displayName;

    private String status;

    private Integer priority;

    private String region;

    private String version;

    private JsonNode capabilities;

    private JsonNode capabilityDefinitions;

    private JsonNode sourceUrls;

    private JsonNode price;

    private JsonNode rateLimit;

    private String modality;

    private String task;

    private String availability;

    private Long maxDurationSeconds;

    private Long minDurationSeconds;

    private List<String> resolutions = List.of();

    private List<String> aspectRatios = List.of();

    private List<Integer> dimensions = List.of();

    private Integer contextLength;

    private Boolean supportsAudio;

    private Boolean supportsReferenceImage;

    private Boolean supportsFirstLastFrame;

    private boolean relayReady;
}
