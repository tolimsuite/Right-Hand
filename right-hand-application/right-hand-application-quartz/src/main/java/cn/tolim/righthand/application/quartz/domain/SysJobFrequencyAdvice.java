package cn.tolim.righthand.application.quartz.domain;

import lombok.Data;

@Data
public class SysJobFrequencyAdvice {
    private Long jobId;

    private String jobName;

    private String target;

    private String jobType;

    private String currentCron;

    private String currentStatus;

    private String baseCron;

    private String recommendedCron;

    private Long recommendedIntervalSeconds;

    private Long currentIntervalSeconds;

    private Integer minIntervalSeconds;

    private Integer maxIntervalSeconds;

    private Boolean daily;

    private String remark;
}
