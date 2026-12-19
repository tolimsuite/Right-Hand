package cn.tolim.righthand.application.core.asset.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserAssetDetailRequest {

    @NotNull(message = "资产ID不能为空")
    private Long id;
}
