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
public class BatchFormImageResult {
    private List<Long> taskIds;

    private List<TaskItem> tasks;

    private List<FailedFormItem> failedForms;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskItem {
        private Long formId;

        private Long taskId;

        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailedFormItem {
        private Long formId;

        private String message;
    }
}
