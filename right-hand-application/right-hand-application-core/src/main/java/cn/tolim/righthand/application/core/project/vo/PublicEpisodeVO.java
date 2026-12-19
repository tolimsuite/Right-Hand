package cn.tolim.righthand.application.core.project.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PublicEpisodeVO {

    private Long episodeId;

    private Long episodeNo;

    private String title;

    @MediaUrl
    private String coverUrl;

    @MediaUrl
    private String videoUrl;
}
