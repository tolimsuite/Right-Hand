package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationService;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.request.dto.BroadcastNotificationRequest;
import cn.tolim.righthand.request.dto.NotificationPageView;
import cn.tolim.righthand.request.dto.NotificationView;
import cn.tolim.righthand.request.web.ApiRoutes;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.ADMIN_NOTIFICATIONS)
public class NotificationAdminController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final NotificationService notifications;

    public NotificationAdminController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "广播通知公告")
    @PostMapping("/broadcast")
    public ResponseEntity<NotificationView> broadcast(@Valid @RequestBody BroadcastNotificationRequest request) {
        Notification notification = notifications.broadcast(new NotificationDraft(NotificationType.ANNOUNCEMENT,
                request.title(), request.body(), request.refType(), request.refId()));
        return ResponseEntity.created(URI.create(ApiRoutes.NOTIFICATIONS + "/" + notification.notificationId().value()))
                .body(NotificationView.of(notification));
    }

    @Operation(summary = "分页查询全部通知")
    @GetMapping
    public NotificationPageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                     @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageResponse<Notification> found = notifications.pageAll(PageRequest.of(
                parseNumber(page, "page", Integer::parseInt), parseNumber(size, "size", Integer::parseInt)));
        return new NotificationPageView(found.items().stream().map(NotificationView::of).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
