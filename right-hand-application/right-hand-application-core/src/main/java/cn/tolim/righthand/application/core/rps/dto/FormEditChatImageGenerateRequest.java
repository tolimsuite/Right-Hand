package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class FormEditChatImageGenerateRequest {
    @NotNull(message = "形态不存在")
    private Long formId;

    @NotBlank(message = "模式不能空")
    private String genMode;

    private List<String> referenceImages;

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
        List<String> result = new ArrayList<>();
        if (referenceImages == null) {
            return result;
        }
        for (String url : referenceImages) {
            if (url != null && !url.isBlank()) {
                result.add(url.trim());
            }
        }
        return result;
    }
}
