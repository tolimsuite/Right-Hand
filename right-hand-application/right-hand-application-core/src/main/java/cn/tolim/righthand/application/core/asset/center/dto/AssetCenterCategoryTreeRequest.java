package cn.tolim.righthand.application.core.asset.center.dto;

import lombok.Data;

@Data
public class AssetCenterCategoryTreeRequest {

    private String keyword;

    private Integer pageNum;

    private Integer pageSize;
}
