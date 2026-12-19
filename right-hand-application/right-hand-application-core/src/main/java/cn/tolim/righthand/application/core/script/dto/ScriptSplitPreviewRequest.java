package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ScriptSplitPreviewRequest {
    private Long firstEpisodeNo;

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotBlank(message = "剧本内容不能为空")
    @Size(max = 4_000_000, message = "剧本文本过大")
    private String scriptText;

    @Size(max = 100, message = "分集词过长")
    private String episodeKeyword;
}
