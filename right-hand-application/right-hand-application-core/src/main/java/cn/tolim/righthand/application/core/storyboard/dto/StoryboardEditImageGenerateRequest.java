package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardEditImageGenerateRequest {
    @NotNull(message = "分镜不存在")
    private Long storyboardId;

    @NotBlank(message = "参考图不能为空")
    private String referenceImage;

    @NotBlank(message = "提示词为空")
    private String prompt;

    @NotBlank(message = "模型不能空")
    private String modelCode;

    @NotBlank(message = "比例不能空")
    private String aspectRatio;

    @NotBlank(message = "清晰度为空")
    private String size;

    @NotNull(message = "张数不能空")
    @Min(value = 1, message = "张数不合法")
    @Max(value = 4, message = "张数不合法")
    private Integer imageCount;

    public List<String> referenceImagesAsList() {
        return referenceImage == null || referenceImage.isBlank()
                ? Collections.emptyList()
                : Collections.singletonList(referenceImage);
    }
}
