package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class FormGenerateRequest {
    @NotEmpty(message = "资产ID不能为空")
    private List<Long> assetIds;

    private String agentCode;

    private String modelCode;
}
