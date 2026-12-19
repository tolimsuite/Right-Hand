package cn.tolim.righthand.application.core.media.dto;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MediaBatchGenerateResponse {

    private String batchId;

    private int totalCount;

    private List<MediaTaskResponse> tasks;
}
