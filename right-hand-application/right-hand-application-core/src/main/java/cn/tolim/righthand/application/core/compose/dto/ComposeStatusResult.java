package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class ComposeStatusResult {

    private String composeBatchId;

    private String status;

    private Integer audioTotal;

    private Integer audioSucceeded;

    private Integer audioFailed;

    @MediaUrl
    private String videoUrl;

    private Long videoDuration;

    private String errorMessage;
}
