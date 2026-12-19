package cn.tolim.righthand.application.core.rps.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpsUpdateFormRequest {

    @NotNull(message = "形态ID不能为空")
    private Long id;

    @Size(max = 100, message = "形态名称不能超过100个字符")
    private String name;

    @Size(max = 200, message = "形象变更原因不能超过200个字符")
    private String changeReason;

    private String promptText;

    @JsonAlias("asset_type")
    private String assetType;

    @JsonAlias("prompt_version")
    private String promptVersion;

    @JsonAlias("appearance_id")
    private Integer appearanceId;

    private String descriptions;
    private String title;

    private String prompt;

    @JsonAlias("prompt_type")
    private String promptType;

    @JsonAlias("aspect_ratio")
    private String aspectRatio;

    private SceneViewpoints viewpoints;

    @JsonAlias("image_usage")
    private String imageUsage;

    private String reference;

    @Data
    public static class SceneViewpoints {
        private String north;
        private String south;
        private String west;
        private String east;
    }
}
