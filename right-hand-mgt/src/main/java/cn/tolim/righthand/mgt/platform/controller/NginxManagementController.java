package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.upgrade.dto.NginxConfigRequest;
import cn.tolim.righthand.application.core.upgrade.service.NginxManagementService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/config/upgrade/nginx")
@RequiredArgsConstructor
public class NginxManagementController {
    private final NginxManagementService nginx;

    @GetMapping
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    @Operation(
            summary = "Reads the managed Nginx configuration",
            description =
                    "Returns the configuration snapshot, revision summary, and current configuration preview, without returning credentials.")
    public AjaxResult configuration() {
        return AjaxResult.success(nginx.configuration());
    }

    @PostMapping("/validate")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:nginx')")
    @Log(title = "Nginx配置校验", businessType = BusinessType.OTHER, isSaveRequestData = false)
    @Operation(
            summary = "Validates the candidate Nginx configuration",
            description =
                    "Only generates and validates a temporary configuration without changing the active configuration; returns a task ID.")
    public AjaxResult validate(@Valid @RequestBody NginxConfigRequest request) {
        return AjaxResult.success(
                Messages.get("message.mgt.platform.controller.nginx_management_controller.1"),
                nginx.submit("NGINX_VALIDATE", request));
    }

    @PostMapping("/apply")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:nginx')")
    @Log(title = "Nginx配置应用", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @Operation(
            summary = "Applies and gracefully reloads Nginx",
            description =
                    "Validates the revision digest, backs up, then writes the managed configuration; automatically restores on failure without restarting the application.")
    public AjaxResult apply(@Valid @RequestBody NginxConfigRequest request) {
        return AjaxResult.success(
                Messages.get("message.mgt.platform.controller.nginx_management_controller.2"),
                nginx.submit("NGINX_APPLY", request));
    }

    @PostMapping("/rollback")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:nginx')")
    @Log(title = "Nginx配置恢复", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @Operation(
            summary = "Restore the previous Nginx configuration",
            description =
                    "Restores only Nginx fields and does not roll back database or other deployment configuration; returns the task ID.")
    public AjaxResult rollback(@Valid @RequestBody NginxConfigRequest request) {
        return AjaxResult.success(
                Messages.get("message.mgt.platform.controller.nginx_management_controller.3"),
                nginx.submit("NGINX_ROLLBACK", request));
    }
}
