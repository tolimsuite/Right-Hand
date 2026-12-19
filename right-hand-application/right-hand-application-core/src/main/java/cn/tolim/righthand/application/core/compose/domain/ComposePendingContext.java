package cn.tolim.righthand.application.core.compose.domain;

import java.util.List;
import lombok.Data;

@Data
public class ComposePendingContext {

    private String composeBatchId;

    private Long userId;

    private Long projectId;

    private Long episodeId;

    private String resolution;

    private String alignStrategy;

    private List<Item> items;

    @Data
    public static class Item {

        private Long audioRecordId;

        private String videoUrl;

        private Double videoDuration;
    }
}
