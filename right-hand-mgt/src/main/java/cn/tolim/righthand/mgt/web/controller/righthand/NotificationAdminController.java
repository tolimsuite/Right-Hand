package cn.tolim.righthand.mgt.web.controller.righthand;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.notification.dto.NotificationAdminRequests;
import cn.tolim.righthand.application.core.notification.service.NotificationService;
import cn.tolim.righthand.application.core.notification.vo.NotificationViews;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/notification")
public class NotificationAdminController {
    private final NotificationService notificationService;

    @PostMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:notification:list')")
    @Operation(
            summary = "Paginated query of in-app system notifications",
            description = "Queries draft, scheduled, published, and withdrawn notifications by status and keyword")
    public AjaxResult list(@Valid @RequestBody NotificationAdminRequests.ListRequest request) {
        return pageResult(notificationService.adminList(request));
    }

    @PostMapping("/detail")
    @PreAuthorize("@ss.hasPermi('system:notification:list')")
    @Operation(
            summary = "Queries details of an in-app system notification",
            description = "Returns the body, optimistic lock version, and fixed recipients")
    public AjaxResult detail(@Valid @RequestBody NotificationAdminRequests.Detail request) {
        return AjaxResult.success(notificationService.adminDetail(request.getId()));
    }

    @PostMapping("/save")
    @PreAuthorize("@ss.hasPermi('system:notification:save')")
    @Log(title = "站内系统通知", businessType = BusinessType.INSERT)
    @Operation(
            summary = "Save in-app system notification draft",
            description = "Create a draft or edit it by expectedVersion and validate actual consumer recipients")
    public AjaxResult save(@Valid @RequestBody NotificationAdminRequests.Save request) {
        return AjaxResult.success(
                notificationService.save(SecurityUtils.getUserId(), SecurityUtils.getUsername(), request));
    }

    @PostMapping("/publish")
    @PreAuthorize("@ss.hasPermi('system:notification:publish')")
    @Log(title = "发布站内系统通知", businessType = BusinessType.UPDATE)
    @Operation(
            summary = "Publishes or schedules an in-app system notification",
            description = "A future scheduledTime enters scheduled state; otherwise publishes immediately")
    public AjaxResult publish(@Valid @RequestBody NotificationAdminRequests.Action request) {
        return AjaxResult.success(
                notificationService.publish(SecurityUtils.getUserId(), SecurityUtils.getUsername(), request));
    }

    @PostMapping("/withdraw")
    @PreAuthorize("@ss.hasPermi('system:notification:withdraw')")
    @Log(title = "撤回站内系统通知", businessType = BusinessType.UPDATE)
    @Operation(
            summary = "Withdraws a published notification",
            description =
                    "After withdrawal, it is immediately hidden from end users and the global visibility revision is advanced")
    public AjaxResult withdraw(@Valid @RequestBody NotificationAdminRequests.Action request) {
        return AjaxResult.success(
                notificationService.withdraw(SecurityUtils.getUserId(), SecurityUtils.getUsername(), request));
    }

    @PostMapping("/cancel-schedule")
    @PreAuthorize("@ss.hasPermi('system:notification:cancelSchedule')")
    @Log(title = "取消定时通知", businessType = BusinessType.UPDATE)
    @Operation(
            summary = "Cancel scheduled publishing",
            description = "Restores a scheduled notification to an editable draft")
    public AjaxResult cancelSchedule(@Valid @RequestBody NotificationAdminRequests.Action request) {
        return AjaxResult.success(
                notificationService.cancelSchedule(SecurityUtils.getUserId(), SecurityUtils.getUsername(), request));
    }

    @PostMapping("/recipients")
    @PreAuthorize("@ss.hasPermi('system:notification:recipients')")
    @Operation(
            summary = "Lists notification recipients with pagination",
            description = "Queries real consumer accounts; disabled accounts are display-only and cannot publish")
    public AjaxResult recipients(@Valid @RequestBody NotificationAdminRequests.Recipients request) {
        return pageResult(notificationService.recipients(request));
    }

    private AjaxResult pageResult(NotificationViews.Page<?> page) {
        return AjaxResult.success(page.getItems())
                .put("total", page.getTotal())
                .put("pageNum", page.getPageNum())
                .put("pageSize", page.getPageSize());
    }
}
