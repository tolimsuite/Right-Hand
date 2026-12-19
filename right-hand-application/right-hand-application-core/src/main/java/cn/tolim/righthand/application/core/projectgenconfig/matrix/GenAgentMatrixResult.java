package cn.tolim.righthand.application.core.projectgenconfig.matrix;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenAgentMatrixResult {

    private String bizCategoryCode;

    private String agentCode;

    private String modelCode;

    private String resolution;

    private String aspectRatio;

    private List<String> agentPool;

    private boolean configured;
}
