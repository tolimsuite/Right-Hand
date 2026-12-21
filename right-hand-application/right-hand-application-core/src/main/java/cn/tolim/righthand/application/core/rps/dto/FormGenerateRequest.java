package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class FormGenerateRequest {
    @NotEmpty(message = "{validation.application_core.asset.dto.user_asset_delete_request.1}")
    private List<Long> assetIds;

    private String agentCode;

    private String modelCode;
}
