package cn.tolim.righthand.application.core.modelhealth.vo;

import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
public class ModelHealthSummaryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String latestStatus;

    private Double availabilityPct;

    private Integer totalChecks;

    private Integer successCount;

    private Integer failCount;

    private Long avgLatencyMs;

    private Long latestLatencyMs;

    private List<ModelHealthBucketVO> items;
}
