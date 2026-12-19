package cn.tolim.righthand.application.core.rps.dto;

import lombok.Data;

@Data
public class RpsQueryRequest {

    private Long projectId;

    private Long episodeId;

    private String assetType;

    private Integer isUse;
}
