package cn.tolim.righthand.application.core.orchestration.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ModelPoolBindingPoolVO {
    private Long id;
    private String funcName;
    private String funcCode;
    private String modelType;
    private String generateMode;
    private String status;
    private boolean configurationValid;
    private int staleModelCount;
    private List<Long> modelIds;
    private int modelCount;
}
