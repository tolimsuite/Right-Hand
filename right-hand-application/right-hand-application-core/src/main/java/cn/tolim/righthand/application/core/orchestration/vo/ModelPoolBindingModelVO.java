package cn.tolim.righthand.application.core.orchestration.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ModelPoolBindingModelVO {
    private Long id;
    private String modelCode;
    private String modelName;
    private String modelType;
    private String generateMode;
    private String status;
    private List<Long> poolIds;
    private List<ModelPoolCapabilityVO> capabilities;
}
