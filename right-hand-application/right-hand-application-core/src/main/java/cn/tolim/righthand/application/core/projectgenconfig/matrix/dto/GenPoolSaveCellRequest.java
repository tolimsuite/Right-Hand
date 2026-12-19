package cn.tolim.righthand.application.core.projectgenconfig.matrix.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.Data;

@Data
public class GenPoolSaveCellRequest {

    @NotBlank(message = "步骤不能空")
    private String step;

    @NotBlank(message = "业务场景不能空")
    private String bizCategoryCode;

    @NotBlank(message = "创作模式不能空")
    private String creationMode;

    @NotBlank(message = "剧本类型不能空")
    private String scriptType;

    private String economyAgent;

    private String economyModel;

    private String economyResolution;

    private String economyAspectRatio;

    private String performanceAgent;

    private String performanceModel;

    private String performanceResolution;

    private String performanceAspectRatio;

    private List<String> extraPoolAgents;
}
