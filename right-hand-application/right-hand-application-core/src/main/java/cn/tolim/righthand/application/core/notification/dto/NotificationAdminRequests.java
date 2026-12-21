package cn.tolim.righthand.application.core.notification.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import lombok.Data;

public final class NotificationAdminRequests {
    private NotificationAdminRequests() {}

    @Data
    public static class ListRequest {
        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.1}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.2}")
        private Integer pageNum = 1;

        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.notification.dto.notification_admin_requests.4}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.5}")
        private Integer pageSize = 20;

        @Pattern(
                regexp = "^(DRAFT|SCHEDULED|PUBLISHED|WITHDRAWN)?$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.6}")
        private String status;

        @Size(max = 50, message = "{validation.application_core.notification.dto.notification_admin_requests.7}")
        private String keyword;
    }

    @Data
    public static class Detail {
        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.8}")
        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.9}")
        private String id;
    }

    @Data
    public static class Save {
        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.9}")
        private String id;

        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.10}")
        private String expectedVersion;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.11}")
        @Size(max = 100, message = "{validation.application_core.notification.dto.notification_admin_requests.12}")
        private String title;

        @Size(max = 500, message = "{validation.application_core.notification.dto.notification_admin_requests.13}")
        private String summary;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.14}")
        @Size(max = 100000, message = "{validation.application_core.notification.dto.notification_admin_requests.15}")
        private String content;

        @Pattern(
                regexp = "^(MARKDOWN|PLAIN_TEXT)?$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.16}")
        private String contentFormat;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.17}")
        @Pattern(
                regexp = "^(ALL|USERS)$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.18}")
        private String recipientType;

        @Size(max = 5000, message = "{validation.application_core.notification.dto.notification_admin_requests.19}")
        private List<
                        @Pattern(
                                regexp = "^[1-9][0-9]{0,18}$",
                                message =
                                        "{validation.application_core.notification.dto.notification_admin_requests.20}")
                        String>
                recipientUserIds = new ArrayList<>();

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "Asia/Shanghai", lenient = OptBoolean.FALSE)
        private Date scheduledTime;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.21}")
        @Size(max = 64, message = "{validation.application_core.notification.dto.notification_admin_requests.22}")
        private String clientRequestId;
    }

    @Data
    public static class Action {
        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.8}")
        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.9}")
        private String id;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.23}")
        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.10}")
        private String expectedVersion;

        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.21}")
        @Size(max = 64, message = "{validation.application_core.notification.dto.notification_admin_requests.22}")
        private String clientRequestId;
    }

    @Data
    public static class Recipients {
        @Size(max = 50, message = "{validation.application_core.notification.dto.notification_admin_requests.7}")
        private String keyword;

        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.1}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.2}")
        private Integer pageNum = 1;

        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.notification.dto.notification_admin_requests.4}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.5}")
        private Integer pageSize = 20;
    }
}
