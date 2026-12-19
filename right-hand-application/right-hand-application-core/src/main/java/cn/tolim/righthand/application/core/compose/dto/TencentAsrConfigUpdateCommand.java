package cn.tolim.righthand.application.core.compose.dto;

import lombok.Data;

@Data
public class TencentAsrConfigUpdateCommand {

    private Boolean enabled;

    private String secretId;

    private String secretKey;

    private String region;

    private String engineModelType;

    private Integer sentenceMaxLength;

    private Integer speakerDiarization;

    private String hotwordId;

    private String hotwordList;

    private Integer timeoutSeconds;

    private Integer maxAttempts;
}
