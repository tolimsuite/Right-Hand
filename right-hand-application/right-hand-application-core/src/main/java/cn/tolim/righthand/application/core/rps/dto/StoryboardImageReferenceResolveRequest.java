package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImageReferenceResolveRequest {
    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "剧集ID不能为空")
    private Long episodeId;

    private String imagePrompt;

    private List<Long> referenceAudioRecordIds;

    private List<Long> referenceAudioIds;
}
