package cn.tolim.righthand.application.core.platform.domain.dto;

import lombok.Data;

@Data
public class ProviderUpstreamTaskQuery {
    private Long startTime;
    private Long endTime;
    private String cursor;
    private Integer limit;
    private String status;
    private String productType;
    private String model;
    private String taskType;
    private String searchType;
    private String searchValue;
}
