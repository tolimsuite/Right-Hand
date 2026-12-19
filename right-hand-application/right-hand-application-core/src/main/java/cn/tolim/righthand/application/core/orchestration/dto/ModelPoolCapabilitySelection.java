package cn.tolim.righthand.application.core.orchestration.dto;

import java.util.List;
import lombok.Data;

@Data
public class ModelPoolCapabilitySelection {
    private Long modelId;
    private Long poolId;
    private List<String> capabilityCodes;
    private String defaultCapabilityCode;
}
