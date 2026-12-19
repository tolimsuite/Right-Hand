package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class ExtractCostEstimateRequest {
    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;

    private List<String> extractTypes;

    private String extractScope;
}
