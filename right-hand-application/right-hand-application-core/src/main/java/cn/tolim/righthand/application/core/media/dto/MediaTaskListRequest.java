package cn.tolim.righthand.application.core.media.dto;

import lombok.Data;

@Data
public class MediaTaskListRequest {

    private Long projectId;

    private Long episodeId;

    private String mediaType;

    private String status;
}
