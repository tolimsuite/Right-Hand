package cn.tolim.righthand.application.core.projectgenconfig.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class SaveProjectGenConfigRequest {
    @NotNull(message = "项目不能空")
    private Long projectId;

    private Long episodeId;

    @NotEmpty(message = "配置不能空")
    private List<ProjectGenConfigItem> configs;
}
