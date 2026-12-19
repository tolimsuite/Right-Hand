package cn.tolim.righthand.application.quartz.domain;

import lombok.Data;

@Data
public class SysJobDbPressure {
    private Double score;

    private String level;

    private Integer activeCount;

    private Integer maxActive;

    private Integer poolingCount;

    private Integer waitThreadCount;

    private Double poolUsagePercent;

    private Boolean available;
}
