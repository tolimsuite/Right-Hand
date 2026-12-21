package cn.tolim.righthand.application.core.projectgenconfig.matrix.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.Data;

@Data
public class GenPoolSaveCellRequest {

    @NotBlank(message = "{validation.application_core.projectgenconfig.matrix.dto.gen_pool_save_cell_request.1}")
    private String step;

    @NotBlank(message = "{validation.application_core.projectgenconfig.matrix.dto.gen_pool_save_cell_request.2}")
    private String bizCategoryCode;

    @NotBlank(message = "{validation.application_core.projectgenconfig.matrix.dto.gen_pool_save_cell_request.3}")
    private String creationMode;

    @NotBlank(message = "{validation.application_core.projectgenconfig.matrix.dto.gen_pool_save_cell_request.4}")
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
