package cn.tolim.righthand.application.core.media.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import java.util.Date;
import lombok.Data;

public final class MediaTaskAnomalyRequests {
    private MediaTaskAnomalyRequests() {}

    @Data
    public static class TaskRecheck {
        @NotBlank
        @Size(min = 2, max = 500)
        private String reason;
    }

    @Data
    public static class ContinueWait {
        @NotBlank
        @Size(max = 500)
        private String reason;

        @NotNull
        @Future
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Shanghai")
        private Date nextReviewTime;
    }

    @Data
    public static class ConfirmFailure {
        @AssertTrue(message = "{validation.application_core.media.dto.media_task_anomaly_requests.1}")
        private boolean confirmed;

        @NotBlank
        @Size(min = 2, max = 500)
        private String reason;
    }
}
