package cn.tolim.righthand.application.core.orchestration.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class OrchestrationImpactVO {
    private String resourceType;
    private Long resourceId;
    private String resourceCode;
    private String resourceName;
    private String bizCategoryCode;
    private long activeReferenceCount;
    private boolean canRetireDirectly;
    private boolean replacementSupported;
    private List<OrchestrationImpactItemVO> references;
    private String historyPolicy;
}
