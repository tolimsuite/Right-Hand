package cn.tolim.righthand.application.core.media.dto;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MediaBatchProgressResponse {

    private String batchId;

    private int totalCount;

    private int completedCount;

    private int succeededCount;

    private int failedCount;

    private int progressPercent;

    private boolean allDone;

    private List<MediaTaskResponse> tasks;
}
