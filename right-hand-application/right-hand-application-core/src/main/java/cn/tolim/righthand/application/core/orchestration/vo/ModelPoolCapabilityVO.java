package cn.tolim.righthand.application.core.orchestration.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ModelPoolCapabilityVO {
    private String code;
    private String label;
    private String generateMode;
    private boolean enabled;
    private boolean defaultCapability;
}
