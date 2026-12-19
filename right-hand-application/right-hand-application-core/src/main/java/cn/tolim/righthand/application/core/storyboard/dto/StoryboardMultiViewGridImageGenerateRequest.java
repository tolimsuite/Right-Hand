package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardMultiViewGridImageGenerateRequest {
    @NotNull(message = "分镜不存在")
    private Long storyboardId;

    @NotBlank(message = "参考图缺失")
    private String imageUrl;

    @NotEmpty(message = "机位必须1或9个")
    private List<@NotBlank(message = "机位不能空") String> angles;

    @NotBlank(message = "模型不能空")
    private String modelCode;

    private String aspectRatio;
}
