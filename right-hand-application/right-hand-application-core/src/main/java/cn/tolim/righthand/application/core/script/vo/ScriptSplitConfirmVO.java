package cn.tolim.righthand.application.core.script.vo;

import java.util.List;
import lombok.Data;

@Data
public class ScriptSplitConfirmVO {

    private Integer totalEpisodes;

    private List<CreatedEpisodeVO> episodes;

    @Data
    public static class CreatedEpisodeVO {

        private Long episodeId;

        private Long episodeNo;

        private String title;

        private String description;

        private Long scriptId;
    }
}
