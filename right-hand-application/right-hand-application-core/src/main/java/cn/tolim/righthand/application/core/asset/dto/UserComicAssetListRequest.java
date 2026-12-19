package cn.tolim.righthand.application.core.asset.dto;

import lombok.Data;

@Data
public class UserComicAssetListRequest {

    private String assetType;

    private String keyword;

    private Integer pageNum;

    private Integer pageSize;
}
