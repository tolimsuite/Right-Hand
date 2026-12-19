package cn.tolim.righthand.application.core.step.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StepStatusVO {

    private Integer currentStep;

    private List<StepDetail> steps;

    @Data
    @Builder
    public static class StepDetail {

        private Integer step;

        private String name;

        private String status;
    }
}
