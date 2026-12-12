package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.request.dto.PermissionView;
import cn.tolim.righthand.request.dto.PermissionsView;
import cn.tolim.righthand.request.dto.RoleView;
import cn.tolim.righthand.request.dto.RolesView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RoleController {

    private final IdentityAdministrationService administrationService;

    public RoleController(IdentityAdministrationService administrationService) {
        this.administrationService = administrationService;
    }

    @Operation(summary = "查询角色列表")
    @GetMapping(ApiRoutes.ROLES)
    public RolesView roles() {
        return new RolesView(administrationService.listRoles().stream().map(RoleView::of).toList());
    }

    @Operation(summary = "查询权限列表")
    @GetMapping(ApiRoutes.PERMISSIONS)
    public PermissionsView permissions() {
        return new PermissionsView(administrationService.listPermissions().stream()
                .map(PermissionView::of)
                .toList());
    }
}
