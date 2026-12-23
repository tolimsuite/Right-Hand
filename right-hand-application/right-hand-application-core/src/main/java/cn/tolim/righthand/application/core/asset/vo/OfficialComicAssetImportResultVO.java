package cn.tolim.righthand.application.core.asset.vo;

public record OfficialComicAssetImportResultVO(
        int sourceTotal,
        int inserted,
        int updated,
        int unchanged,
        int styleCount,
        int categoryRelations,
        int categoryRelationsInserted) {}
