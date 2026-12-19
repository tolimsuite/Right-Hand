package cn.tolim.righthand.application.core.rps.dto;

import lombok.Data;

@Data
public class RpsFormListRequest {
    private Long projectId;

    private Long episodeId;

    private String assetType;

    private Long assetId;
}
