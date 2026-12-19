package cn.tolim.righthand.application.core.notify.vo;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;

@Data
public class WechatTemplatePayload {
    private String openid;

    private String templateId;

    private String url;

    private String clientMsgId;

    private Map<String, String> data = new LinkedHashMap<>();
}
