package cn.tolim.righthand.application.core.rps.dto;

import lombok.Data;

@Data
public class RpsFormImageListRequest {
    private Long projectId;

    private Long episodeId;

    private Long assetId;

    private Long formId;

    private String assetType;

    private Integer isUse;
}
