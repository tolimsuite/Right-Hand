package cn.tolim.righthand.application.core.modelhealth.vo;

import java.io.Serializable;
import lombok.Data;

@Data
public class ModelHealthBucketVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String bucketTime;

    private String status;

    private Integer successCount;

    private Integer failCount;

    private Long avgLatencyMs;

    private String errorMessage;
}
