package cn.tolim.righthand.application.core.canvas.model;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class CanvasLibraryModel {
    private String id;
    private String modelId;
    private Integer versionNo;
    private String name;
    private String categoryId;
    private String categoryName;
    private String tags;
    private String status;

    @MediaUrl
    private String storagePath;

    @MediaUrl
    private String thumbnailPath;

    private String thumbnailUrl;
    private Long fileSize;
    private String contentHash;
    private String metadataJson;
    private Integer revision;
    private String createTime;
}
