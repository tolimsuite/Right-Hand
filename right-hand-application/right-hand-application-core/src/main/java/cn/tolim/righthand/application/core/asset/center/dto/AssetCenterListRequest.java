package cn.tolim.righthand.application.core.asset.center.dto;

import lombok.Data;

@Data
public class AssetCenterListRequest {

    private Long projectId;

    private Long episodeId;

    private String categoryCode;

    private Integer pageNum;

    private Integer pageSize;
}
