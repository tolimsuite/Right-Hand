package cn.tolim.righthand.application.core.notify.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class WechatNotifyPublicVO {
    private Boolean enabled;

    @Builder.Default
    private BigDecimal balanceReminderThreshold = BigDecimal.ZERO;

    @Builder.Default
    private List<String> rules = new ArrayList<>();

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean userEnabled;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean wechatBound;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean pushAvailable;
}
