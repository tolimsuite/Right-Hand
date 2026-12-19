package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class AssetExtractRequest {
    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;

    @NotEmpty(message = "提取类型不能为空")
    @Size(max = 3, message = "提取类型过多")
    private List<String> extractTypes;

    private String extractScope;

    @NotEmpty(message = "智能体编码不能为空")
    private Map<String, String> agentCodes;

    private Map<String, String> modelCodes;

    private Boolean overwrite;
}
