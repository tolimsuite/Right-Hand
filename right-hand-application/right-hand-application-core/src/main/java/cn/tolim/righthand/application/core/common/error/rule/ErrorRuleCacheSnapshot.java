package cn.tolim.righthand.application.core.common.error.rule;

import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import java.util.List;
import lombok.Data;

@Data
public class ErrorRuleCacheSnapshot {

    public static final String CURRENT_VERSION = "1.0";

    private String version;
    private String exportTime;
    private int ruleCount;
    private List<RightHandProviderErrorRule> rules;
}
