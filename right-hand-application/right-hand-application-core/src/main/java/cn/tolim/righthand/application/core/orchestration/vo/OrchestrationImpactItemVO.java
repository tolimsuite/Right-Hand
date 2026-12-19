package cn.tolim.righthand.application.core.orchestration.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrchestrationImpactItemVO {
    private String type;

    private String label;

    private long count;

    private String action;
}
