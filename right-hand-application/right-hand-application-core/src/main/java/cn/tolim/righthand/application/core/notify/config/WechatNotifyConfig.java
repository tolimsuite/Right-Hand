package cn.tolim.righthand.application.core.notify.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class WechatNotifyConfig {
    private Boolean enabled = Boolean.FALSE;

    private String jumpUrlBase;

    private Integer dailyUserLimit = 20;

    private Integer minuteUserLimit = 3;

    private BigDecimal balanceReminderThreshold = BigDecimal.ZERO;

    private Map<String, WechatNotifyTemplateConfig> templates = new LinkedHashMap<>();
}
