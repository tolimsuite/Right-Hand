package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpsFormImageCreateRequest {
    @NotNull(message = "形态ID不能为空")
    private Long formId;

    @NotBlank(message = "图片地址不能为空")
    @MediaUrl
    private String imageUrl;

    @Size(max = 120, message = "图片名称不能超过120个字符")
    private String name;

    @NotBlank(message = "来源类型不能为空")
    private String sourceType;
}
