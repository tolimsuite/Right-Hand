package cn.tolim.righthand.application.core.media.dto;

import java.util.List;
import lombok.Data;

@Data
public class MediaBatchGenerateRequest {

    private Long projectId;

    private Long episodeId;

    private List<BatchGenerateItem> items;

    @Data
    public static class BatchGenerateItem {

        private String mediaType;

        private MediaImageGenerateRequest imageRequest;

        private MediaVideoGenerateRequest videoRequest;
    }
}
