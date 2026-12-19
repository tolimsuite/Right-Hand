package cn.tolim.righthand.application.core.episode.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserEpisodeCreateRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotBlank(message = "单集标题不能为空")
    @Size(max = 100, message = "单集标题不能超过100个字符")
    private String comicTitle;

    @Size(max = 500, message = "单集描述不能超过500个字符")
    private String comicDesc;

    @MediaUrl
    @Size(max = 500, message = "封面地址过长")
    private String comicCoverUrl;

    private String genMode;

    private String creationMode;
}
