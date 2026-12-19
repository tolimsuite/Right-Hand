package cn.tolim.righthand.mgt.platform.monitor.vo;

import lombok.Data;

@Data
public class ProviderQueueStatVo {
    private Long providerId;

    private String providerName;

    private String providerCode;

    private String status;

    private Integer concurrencyLimit;

    private boolean limited;

    private long running;

    private long waiting;

    private Integer usagePercent;

    private boolean saturated;

    private int modelCount;
}
