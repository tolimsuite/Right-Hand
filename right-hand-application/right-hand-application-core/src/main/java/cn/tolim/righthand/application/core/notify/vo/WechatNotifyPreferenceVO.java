package cn.tolim.righthand.application.core.notify.vo;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class WechatNotifyPreferenceVO {
    private Boolean systemEnabled;

    private Boolean userEnabled;

    private Boolean wechatBound;

    @Builder.Default
    private BigDecimal balanceReminderThreshold = BigDecimal.ZERO;

    @Builder.Default
    private List<String> rules = new ArrayList<>();
}
