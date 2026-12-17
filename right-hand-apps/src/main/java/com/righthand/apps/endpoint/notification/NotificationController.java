package com.righthand.apps.endpoint.notification;

import com.righthand.identity.service.IdentityService;
import com.righthand.notification.service.notification.MarkAllReadView;
import com.righthand.notification.service.delivery.NotificationDeliveryView;
import com.righthand.notification.service.notification.NotificationService;
import com.righthand.notification.service.notification.NotificationView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/notifications")
public class NotificationController {
    private final NotificationService notificationService;
    private final IdentityService identityService;

    public NotificationController(
            NotificationService notificationService,
            IdentityService identityService) {
        this.notificationService = notificationService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                notificationService.list(identityService.currentPrincipal(), page, size),
                NotificationController::toResponse);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(
                notificationService.unreadCount(identityService.currentPrincipal()));
    }

    @GetMapping("/deliveries")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<NotificationDeliveryResponse> listDeliveries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        return PageResponse.from(
                notificationService.listDeliveries(
                        identityService.currentPrincipal(), page, size, status),
                NotificationController::toDeliveryResponse);
    }

    @GetMapping("/{notificationId}")
    @PreAuthorize("isAuthenticated()")
    public NotificationResponse detail(@PathVariable long notificationId) {
        return toResponse(notificationService.detail(
                notificationId, identityService.currentPrincipal()));
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    public ReadAllResponse readAll() {
        MarkAllReadView result = notificationService.markAllRead(identityService.currentPrincipal());
        return new ReadAllResponse(result.markedCount(), result.unreadCount());
    }

    @PostMapping("/{notificationId}/read")
    @PreAuthorize("isAuthenticated()")
    public NotificationResponse markRead(@PathVariable long notificationId) {
        return toResponse(notificationService.markRead(
                notificationId, identityService.currentPrincipal()));
    }

    private static NotificationResponse toResponse(NotificationView notification) {
        return new NotificationResponse(
                notification.id(),
                notification.type(),
                notification.title(),
                notification.body(),
                notification.resourceType(),
                notification.resourceId(),
                notification.readAt(),
                notification.createdAt());
    }

    private static NotificationDeliveryResponse toDeliveryResponse(NotificationDeliveryView delivery) {
        return new NotificationDeliveryResponse(
                delivery.id(),
                delivery.notificationId(),
                delivery.webhookId(),
                delivery.status(),
                delivery.attempts(),
                delivery.nextAttemptAt(),
                delivery.lastError(),
                delivery.createdAt(),
                delivery.updatedAt());
    }

    public record NotificationResponse(
            long id,
            String type,
            String title,
            String body,
            String resourceType,
            String resourceId,
            Instant readAt,
            Instant createdAt) {
    }

    public record UnreadCountResponse(long count) {
    }

    public record ReadAllResponse(long markedCount, long unreadCount) {
    }

    public record NotificationDeliveryResponse(
            long id,
            long notificationId,
            long webhookId,
            String status,
            int attempts,
            Instant nextAttemptAt,
            String lastError,
            Instant createdAt,
            Instant updatedAt) {
    }
}
