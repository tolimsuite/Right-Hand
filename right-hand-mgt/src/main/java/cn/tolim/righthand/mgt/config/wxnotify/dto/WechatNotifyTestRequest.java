package cn.tolim.righthand.mgt.config.wxnotify.dto;

import lombok.Data;

@Data
public class WechatNotifyTestRequest {
    private String openid;

    private String eventType;
}
