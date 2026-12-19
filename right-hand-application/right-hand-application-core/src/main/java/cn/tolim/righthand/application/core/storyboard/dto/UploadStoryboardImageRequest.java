package cn.tolim.righthand.application.core.storyboard.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UploadStoryboardImageRequest {

    @NotNull(message = "项目不能为空")
    private Long projectId;

    @NotNull(message = "剧集不能为空")
    private Long episodeId;

    @NotNull(message = "分镜不能为空")
    private Long storyboardId;

    @NotBlank(message = "文件不能为空")
    @MediaUrl
    private String imageUrl;

    @Pattern(regexp = "image|video", message = "媒体类型有误")
    private String mediaType = "image";

    private Integer videoDuration;
}
