package cn.tolim.righthand.mgt.platform.monitor.vo;

import lombok.Data;

@Data
public class ModelQueueStatVo {
    private Long id;

    private String modelCode;

    private String modelName;

    private String realModelCode;

    private String modelType;

    private String generateMode;

    private Long providerId;

    private boolean officialRelayActive;

    private String providerName;

    private String status;

    private Integer concurrencyLimit;

    private boolean limited;

    private long running;

    private long waiting;

    private Integer usagePercent;

    private boolean saturated;

    private Long recentUsage;
}
