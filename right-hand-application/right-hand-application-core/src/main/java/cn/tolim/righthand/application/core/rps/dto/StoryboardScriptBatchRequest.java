package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardScriptBatchRequest {
    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "剧集ID不能为空")
    private Long episodeId;

    @Size(max = 100, message = "批量过多")
    private List<Long> sceneIds;

    private String agentCode;

    private String modelCode;

    private String mode;

    private Boolean overwrite;
}
