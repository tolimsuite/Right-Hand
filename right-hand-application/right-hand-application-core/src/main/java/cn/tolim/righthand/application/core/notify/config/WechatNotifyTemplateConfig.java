package cn.tolim.righthand.application.core.notify.config;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;

@Data
public class WechatNotifyTemplateConfig {
    private Boolean enabled = Boolean.TRUE;

    private String title;

    private String templateId;

    private Map<String, String> fields = new LinkedHashMap<>();
}
