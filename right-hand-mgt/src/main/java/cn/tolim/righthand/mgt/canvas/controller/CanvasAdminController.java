package cn.tolim.righthand.mgt.canvas.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import cn.tolim.righthand.application.core.canvas.service.CanvasAdminService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/canvas")
public class CanvasAdminController extends BaseController {
    @Resource
    private CanvasAdminService canvasAdminService;

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:project:list')")
    @GetMapping("/project/list")
    public AjaxResult projects(
            @RequestParam(required = false) String projectName,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return success(canvasAdminService.projects(projectName, ownerUserId, status, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:project:query')")
    @GetMapping("/project/{projectId}")
    public AjaxResult project(@PathVariable Long projectId) {
        return success(canvasAdminService.projectDetail(projectId));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:config:query')")
    @GetMapping("/config")
    public AjaxResult config() {
        return success(canvasAdminService.config());
    }

    @Log(title = "画布协作配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('right-hand:canvas:config:edit')")
    @PutMapping("/config")
    public AjaxResult updateConfig(@Valid @RequestBody CanvasRequests.AdminConfig request) {
        canvasAdminService.updateConfig(request, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:entitlement:list')")
    @GetMapping("/entitlement/default")
    public AjaxResult defaults() {
        return success(canvasAdminService.defaultEntitlements());
    }

    @Log(title = "画布默认权益", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('right-hand:canvas:entitlement:edit')")
    @PutMapping("/entitlement/default")
    public AjaxResult updateDefaults(@Valid @RequestBody CanvasRequests.DefaultEntitlements request) {
        canvasAdminService.updateDefaultEntitlements(request, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:entitlement:list')")
    @GetMapping("/entitlement/override/list")
    public AjaxResult overrides(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String entitlementCode,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return success(canvasAdminService.overrides(userId, entitlementCode, status, pageNum, pageSize));
    }

    @Log(title = "画布用户权益", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('right-hand:canvas:entitlement:edit')")
    @PostMapping("/entitlement/override")
    public AjaxResult addOverride(@Valid @RequestBody CanvasRequests.EntitlementOverride request) {
        return success(
                java.util.Map.of("id", JsonSafeId.value(canvasAdminService.createOverride(request, getUsername()))));
    }

    @Log(title = "画布用户权益", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('right-hand:canvas:entitlement:edit')")
    @PostMapping("/entitlement/override/revoke")
    public AjaxResult revokeOverride(@Valid @RequestBody CanvasRequests.RevokeOverride request) {
        canvasAdminService.revokeOverride(request, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:session:list')")
    @GetMapping("/session/list")
    public AjaxResult sessions(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return success(canvasAdminService.sessions(projectId, userId, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:session:list')")
    @GetMapping("/lock/list")
    public AjaxResult locks(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long workspaceId,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return success(canvasAdminService.locks(projectId, workspaceId, userId, pageNum, pageSize));
    }

    @Log(title = "画布在线会话", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('right-hand:canvas:session:terminate')")
    @PostMapping("/session/terminate")
    public AjaxResult terminate(@Valid @RequestBody CanvasRequests.TerminateSession request) {
        canvasAdminService.terminateSession(request, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvas:audit:list')")
    @GetMapping("/audit/list")
    public AjaxResult audits(
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) Long targetUserId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return success(canvasAdminService.audits(operator, targetUserId, action, pageNum, pageSize));
    }
}
