package cn.tolim.righthand.application.core.media.dto;

import lombok.Data;

@Data
public class MediaBatchProgressRequest {

    private String batchId;

    private Boolean pollRemote;
}
