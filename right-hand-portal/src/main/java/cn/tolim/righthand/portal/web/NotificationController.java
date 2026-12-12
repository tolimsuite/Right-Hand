package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationService;
import cn.tolim.righthand.request.dto.NotificationPageView;
import cn.tolim.righthand.request.dto.NotificationUnreadCountView;
import cn.tolim.righthand.request.dto.NotificationView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.NOTIFICATIONS)
public class NotificationController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "分页查询通知列表")
    @GetMapping
    public NotificationPageView list(Authentication authentication,
                                     @RequestParam(name = "unread", defaultValue = "false") boolean unread,
                                     @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                     @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageResponse<Notification> found = notifications.inbox(subject(authentication), unread,
                PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                        parseNumber(size, "size", Integer::parseInt)));
        return new NotificationPageView(found.items().stream().map(NotificationView::of).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "标记通知为已读")
    @PostMapping("/{notificationId}/read")
    public NotificationView markRead(@PathVariable("notificationId") String notificationId,
                                     Authentication authentication) {
        return NotificationView.of(notifications.markRead(subject(authentication), Id.of(notificationId)));
    }

    @Operation(summary = "查询未读通知数量")
    @GetMapping("/unread-count")
    public NotificationUnreadCountView unreadCount(Authentication authentication) {
        return new NotificationUnreadCountView(notifications.unreadCount(subject(authentication)));
    }

    private static String subject(Authentication authentication) {
        if (authentication == null) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        if (authentication.getPrincipal() instanceof OidcUser oidcUser) {
            return oidcUser.getSubject();
        }
        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        return name;
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
