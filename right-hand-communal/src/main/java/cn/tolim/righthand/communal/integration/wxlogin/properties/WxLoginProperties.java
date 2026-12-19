package cn.tolim.righthand.communal.integration.wxlogin.properties;

import lombok.Data;

@Data
public class WxLoginProperties {

    private Boolean enabled;

    private String appId;

    private String secret;

    private String token;

    private String encodingAesKey;

    private String subscribeReplyContent;

    private Integer qrcodeExpireSeconds = 300;
}
