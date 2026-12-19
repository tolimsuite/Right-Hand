package cn.tolim.righthand.application.core.script.vo;

import java.util.List;
import lombok.Data;

@Data
public class ScriptSplitPreviewVO {
    private Long firstEpisodeNo;

    private Integer totalEpisodes;

    private Integer totalCharCount;

    private String episodeKeyword;

    private List<ScriptSplitEpisodeItemVO> items;
}
