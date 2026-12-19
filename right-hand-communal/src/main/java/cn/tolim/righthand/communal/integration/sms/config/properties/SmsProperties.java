package cn.tolim.righthand.communal.integration.sms.config.properties;

import lombok.Data;

@Data
public class SmsProperties {

    private Boolean enabled;

    private String endpoint;

    private String accessKeyId;

    private String accessKeySecret;

    private String signName;

    private String sdkAppId;

    private String smsBaoUsername;

    private String smsBaoApiKey;

    private String smsBaoProductId;

    private String smsBaoContentTemplate;
}
