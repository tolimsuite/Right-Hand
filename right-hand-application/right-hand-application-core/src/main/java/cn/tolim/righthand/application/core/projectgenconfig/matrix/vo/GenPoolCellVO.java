package cn.tolim.righthand.application.core.projectgenconfig.matrix.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenPoolCellVO {

    private String step;

    private String bizCategoryCode;

    private String creationMode;

    private String scriptType;

    private String economyAgent;

    private String economyModel;

    private String economyResolution;

    private String economyAspectRatio;

    private String performanceAgent;

    private String performanceModel;

    private String performanceResolution;

    private String performanceAspectRatio;

    private List<String> poolAgents;
}
