package com.righthand.server.endpoint;

import com.righthand.identity.service.IdentityAdminService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin")
public class AdminIdentityController {
    private final IdentityAdminService identityAdminService;

    public AdminIdentityController(IdentityAdminService identityAdminService) {
        this.identityAdminService = identityAdminService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<UserResponse> listUsers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(identityAdminService.listUsers(query, status, page, size),
                AdminIdentityController::toUser);
    }

    @GetMapping("/users/{userId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public UserResponse getUser(@PathVariable long userId) {
        return toUser(identityAdminService.getUser(userId));
    }

    @PatchMapping("/users/{userId}/status")
    @PreAuthorize("hasAuthority('admin:manage')")
    public UserResponse updateUserStatus(
            @PathVariable long userId, @Valid @RequestBody UpdateStatusRequest request) {
        return toUser(identityAdminService.updateUserStatus(userId, request.status()));
    }

    @PutMapping("/users/{userId}/roles")
    @PreAuthorize("hasAuthority('admin:manage')")
    public UserResponse replaceUserRoles(
            @PathVariable long userId, @Valid @RequestBody ReplaceRolesRequest request) {
        return toUser(identityAdminService.replaceUserRoles(userId, request.roleCodes()));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('admin:manage')")
    public List<RoleResponse> listRoles() {
        return identityAdminService.listRoles().stream().map(AdminIdentityController::toRole).toList();
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<RoleResponse> createRole(@Valid @RequestBody CreateRoleRequest request) {
        RoleResponse created = toRole(identityAdminService.createRole(request.code(), request.name()));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_V1 + "/admin/roles/{roleId}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/roles/{roleId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public RoleResponse updateRole(@PathVariable long roleId, @Valid @RequestBody UpdateRoleRequest request) {
        return toRole(identityAdminService.updateRole(roleId, request.name()));
    }

    @DeleteMapping("/roles/{roleId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRole(@PathVariable long roleId) {
        identityAdminService.deleteRole(roleId);
    }

    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('admin:manage')")
    public RoleResponse replaceRolePermissions(
            @PathVariable long roleId, @Valid @RequestBody ReplacePermissionsRequest request) {
        return toRole(identityAdminService.replaceRolePermissions(roleId, request.permissionCodes()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('admin:manage')")
    public List<PermissionResponse> listPermissions() {
        return identityAdminService.listPermissions().stream()
                .map(view -> new PermissionResponse(view.id(), view.code(), view.description()))
                .toList();
    }

    private static UserResponse toUser(IdentityAdminService.UserView view) {
        return new UserResponse(view.id(), view.username(), view.email(), view.status(),
                view.issuer(), view.subject(), view.createdAt(), view.roles());
    }

    private static RoleResponse toRole(IdentityAdminService.RoleView view) {
        return new RoleResponse(view.id(), view.code(), view.name(), view.permissionCodes(), view.userCount());
    }

    public record UpdateStatusRequest(@NotBlank @Size(max = 32) String status) {
    }

    public record ReplaceRolesRequest(@NotNull List<@NotBlank String> roleCodes) {
    }

    public record CreateRoleRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String name) {
    }

    public record UpdateRoleRequest(@NotBlank @Size(max = 128) String name) {
    }

    public record ReplacePermissionsRequest(@NotNull List<@NotBlank String> permissionCodes) {
    }

    public record UserResponse(
            long id, String username, String email, String status, String issuer, String subject,
            Instant createdAt, List<String> roles) {
    }

    public record RoleResponse(long id, String code, String name, List<String> permissionCodes, long userCount) {
    }

    public record PermissionResponse(long id, String code, String description) {
    }
}
