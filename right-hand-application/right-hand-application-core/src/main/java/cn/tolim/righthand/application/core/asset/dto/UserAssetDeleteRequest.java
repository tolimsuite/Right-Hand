package cn.tolim.righthand.application.core.asset.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserAssetDeleteRequest {

    @NotNull(message = "{validation.application_core.asset.dto.user_asset_delete_request.1}")
    private Long id;
}
