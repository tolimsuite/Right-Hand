package cn.tolim.righthand.application.core.rps.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchFormGenerateResult {
    private List<Long> taskIds;

    private List<TaskItem> tasks;

    private List<FailedAssetItem> failedAssets;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskItem {
        private Long assetId;

        private Long taskId;

        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailedAssetItem {
        private Long assetId;

        private String message;
    }
}
