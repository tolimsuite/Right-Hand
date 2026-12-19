package cn.tolim.righthand.application.core.storyboard.dto;

import cn.tolim.righthand.application.core.domain.dto.GenerationParams;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenerateMediaRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    @NotBlank(message = "生成类型不能为空")
    private String genType;

    @NotNull(message = "模型ID不能为空")
    private Long modelId;

    private String userInputText;

    private Long baseImageId;

    private Long firstImageId;

    private Long lastImageId;

    private Integer videoDuration;

    private String aspectRatio;

    private String soundDesc;

    private GenerationParams genParams;
}
