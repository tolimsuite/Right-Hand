package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImageWithPromptRequest {
    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "剧集ID不能为空")
    private Long episodeId;

    @NotEmpty(message = "分镜不能为空")
    private List<@NotNull(message = "分镜不能为空") Long> storyboardIds;

    private String agentCode;

    private String modelCode;

    private Boolean overwrite;

    private String genAgentCode;

    private String genModelName;

    private String genAspectRatio;

    private String genSize;

    private String genNegativePrompt;
}
