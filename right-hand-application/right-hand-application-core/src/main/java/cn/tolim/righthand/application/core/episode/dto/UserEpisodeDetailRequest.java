package cn.tolim.righthand.application.core.episode.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserEpisodeDetailRequest {

    @NotNull(message = "剧集ID不能为空")
    private Long id;
}
