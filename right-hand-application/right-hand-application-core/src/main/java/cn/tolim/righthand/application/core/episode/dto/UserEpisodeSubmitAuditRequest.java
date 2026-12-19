package cn.tolim.righthand.application.core.episode.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserEpisodeSubmitAuditRequest {

    @NotNull(message = "剧集ID不能为空")
    private Long id;
}
