package cn.tolim.righthand.application.core.heart;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class HeartRouteCatalog {
    private String version;

    private String registryVersion;

    private Integer registryRevision;

    private String updatedAt;

    private String source;

    private boolean degraded;

    private String degradationReason;

    private boolean routingEnabled;

    private String strategy;

    private int count;

    private List<HeartRouteView> models = new ArrayList<>();
}
