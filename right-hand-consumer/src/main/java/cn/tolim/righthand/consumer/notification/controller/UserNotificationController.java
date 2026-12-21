package cn.tolim.righthand.consumer.notification.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.notification.dto.NotificationUserRequests;
import cn.tolim.righthand.application.core.notification.service.NotificationRealtimeService;
import cn.tolim.righthand.application.core.notification.service.NotificationService;
import cn.tolim.righthand.application.core.notification.vo.NotificationViews;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/notification")
public class UserNotificationController {
    private final NotificationService notificationService;
    private final NotificationRealtimeService realtimeService;

    @PostMapping("/list")
    @Operation(
            summary = "Paginated query of the caller's system notifications",
            description =
                    "Provides stable pagination in descending order of publish time and publish sequence, with filtering by read status")
    public AjaxResult list(@Valid @RequestBody NotificationUserRequests.ListRequest request) {
        Long userId = requireCUser();
        NotificationViews.Page<NotificationViews.UserNotification> page = notificationService.userList(userId, request);
        return AjaxResult.success(page.getItems())
                .put("total", page.getTotal())
                .put("pageNum", page.getPageNum())
                .put("pageSize", page.getPageSize())
                .put("stateVersion", page.getStateVersion());
    }

    @PostMapping("/detail")
    @Operation(
            summary = "Query details of the caller's system notification",
            description = "Returns only the content of published notifications visible to the current account")
    public AjaxResult detail(@Valid @RequestBody NotificationUserRequests.IdRequest request) {
        return AjaxResult.success(notificationService.userDetail(requireCUser(), request.getId()));
    }

    @PostMapping("/unread")
    @Operation(
            summary = "Queries the current user's notification unread status",
            description = "Returns unreadCount and stateVersion in a consistent snapshot")
    public AjaxResult unread(@Valid @RequestBody NotificationUserRequests.StateRequest request) {
        return AjaxResult.success(notificationService.unread(requireCUser()));
    }

    @PostMapping("/read")
    @Operation(
            summary = "Marks a notification of the current user as read",
            description = "Lazily writes on first read; repeated requests remain idempotent")
    public AjaxResult read(@Valid @RequestBody NotificationUserRequests.IdRequest request) {
        return AjaxResult.success(notificationService.read(requireCUser(), request.getId()));
    }

    @PostMapping("/read-all")
    @Operation(
            summary = "Mark all of the caller's current notifications as read",
            description =
                    "Establishes a concurrency-safe watermark using the strict publish sequence, so messages published concurrently are not misread")
    public AjaxResult readAll(@Valid @RequestBody NotificationUserRequests.StateRequest request) {
        return AjaxResult.success(notificationService.readAll(requireCUser()));
    }

    @PostMapping("/ticket")
    @Operation(
            summary = "Issue a notification WebSocket ticket",
            description =
                    "Returns a short-lived single-use ticket; the ticket must be provided via Sec-WebSocket-Protocol and must not be appended to the URL")
    public AjaxResult ticket(@Valid @RequestBody NotificationUserRequests.Ticket request) {
        Long userId = requireCUser();
        LoginUser loginUser = SecurityUtils.getLoginUser();
        return AjaxResult.success(
                realtimeService.createTicket(userId, loginUser.getToken(), request.getKnownStateVersion()));
    }

    private Long requireCUser() {
        Long userId = SecurityUtils.getUserId();
        if (SecurityUtils.isBackendUser() || !notificationService.isActiveCUser(userId)) {
            ApiErrorDetails detail = new ApiErrorDetails();
            detail.setErrorCode("NOTIFICATION_C_USER_REQUIRED");
            detail.setReason(Messages.get("error.consumer.notification.controller.user_notification_controller.2"));
            throw new ServiceException(
                            Messages.get("error.consumer.notification.controller.user_notification_controller.1"),
                            HttpStatus.FORBIDDEN)
                    .setClientErrorData(detail);
        }
        return userId;
    }
}
