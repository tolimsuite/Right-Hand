package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class RpsFormImageUpdateRequest {
    @NotNull(message = "图片ID不能为空")
    private Long imageId;

    @Size(max = 120, message = "图片名称不能超过120个字符")
    private String name;

    @MediaUrl
    private String imageUrl;

    private Integer descriptionIndex;

    private List<String> referenceImages;
}
