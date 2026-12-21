package cn.tolim.righthand.application.core.notification.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

public final class NotificationUserRequests {
    private NotificationUserRequests() {}

    @Data
    public static class ListRequest {
        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.1}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.2}")
        private Integer pageNum = 1;

        @Min(value = 1, message = "{validation.application_core.notification.dto.notification_admin_requests.3}")
        @Max(value = 100, message = "{validation.application_core.notification.dto.notification_admin_requests.4}")
        @NotNull(message = "{validation.application_core.notification.dto.notification_admin_requests.5}")
        private Integer pageSize = 20;

        private Boolean isRead;
    }

    @Data
    public static class IdRequest {
        @NotBlank(message = "{validation.application_core.notification.dto.notification_admin_requests.8}")
        @Pattern(
                regexp = "^[1-9][0-9]{0,18}$",
                message = "{validation.application_core.notification.dto.notification_admin_requests.9}")
        private String id;
    }

    @Data
    public static class StateRequest {}

    @Data
    public static class Ticket {
        @Size(max = 64, message = "{validation.application_core.notification.dto.notification_user_requests.1}")
        @Pattern(
                regexp = "^([0-9]+:[0-9]+)?$",
                message = "{validation.application_core.notification.dto.notification_user_requests.2}")
        private String knownStateVersion;
    }
}
