package cn.tolim.righthand.application.core.modelhealth.vo;

import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
public class ModelHealthTimelineVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long providerId;

    private String providerCode;

    private String providerName;

    private String modelCode;

    private String modelName;

    private String modelType;

    private Boolean enabled;

    private String latestStatus;

    private Double availabilityPct;

    private Integer totalChecks;

    private Integer successCount;

    private Integer failCount;

    private Long avgLatencyMs;

    private Long latestLatencyMs;

    private Double availability7dPct;

    private Double availability15dPct;

    private Double availability30dPct;

    private Long avgLatency7dMs;

    private List<ModelHealthBucketVO> items;
}
