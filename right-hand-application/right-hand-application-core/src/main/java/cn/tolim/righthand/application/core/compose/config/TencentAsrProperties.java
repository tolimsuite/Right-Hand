package cn.tolim.righthand.application.core.compose.config;

import lombok.Data;

@Data
public class TencentAsrProperties {

    private Boolean enabled = false;

    private String secretId;

    private String secretKey;

    private String region = "ap-guangzhou";

    private String engineModelType = "16k_zh_en_2.0";

    private int sentenceMaxLength = 10;

    private int speakerDiarization = 0;

    private String hotwordId;

    private String hotwordList;

    private int timeoutSeconds = 180;

    private int maxAttempts = 2;
}
