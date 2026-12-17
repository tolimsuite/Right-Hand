package com.righthand.apps.endpoint.identity;

import com.righthand.identity.service.IdentityMgtService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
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
@RequestMapping(ApiPaths.API_PATH + "/mgt")
public class MgtIdentityController {
    private final IdentityMgtService identityMgtService;

    public MgtIdentityController(IdentityMgtService identityMgtService) {
        this.identityMgtService = identityMgtService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public PageResponse<UserResponse> listUsers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(identityMgtService.listUsers(query, status, page, size),
                MgtIdentityController::toUser);
    }

    @GetMapping("/users/{userId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public UserResponse getUser(@PathVariable long userId) {
        return toUser(identityMgtService.getUser(userId));
    }

    @PatchMapping("/users/{userId}/status")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public UserResponse updateUserStatus(
            @PathVariable long userId, @Valid @RequestBody UpdateStatusRequest request) {
        return toUser(identityMgtService.updateUserStatus(userId, request.status()));
    }

    @PutMapping("/users/{userId}/roles")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public UserResponse replaceUserRoles(
            @PathVariable long userId, @Valid @RequestBody ReplaceRolesRequest request) {
        return toUser(identityMgtService.replaceUserRoles(userId, request.roleCodes()));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public List<RoleResponse> listRoles() {
        return identityMgtService.listRoles().stream().map(MgtIdentityController::toRole).toList();
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public ResponseEntity<RoleResponse> createRole(@Valid @RequestBody CreateRoleRequest request) {
        RoleResponse created = toRole(identityMgtService.createRole(request.code(), request.name()));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/mgt/roles/{roleId}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/roles/{roleId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public RoleResponse updateRole(@PathVariable long roleId, @Valid @RequestBody UpdateRoleRequest request) {
        return toRole(identityMgtService.updateRole(roleId, request.name()));
    }

    @DeleteMapping("/roles/{roleId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRole(@PathVariable long roleId) {
        identityMgtService.deleteRole(roleId);
    }

    @PutMapping("/roles/{roleId}/permissions")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public RoleResponse replaceRolePermissions(
            @PathVariable long roleId, @Valid @RequestBody ReplacePermissionsRequest request) {
        return toRole(identityMgtService.replaceRolePermissions(roleId, request.permissionCodes()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public List<PermissionResponse> listPermissions() {
        return identityMgtService.listPermissions().stream()
                .map(view -> new PermissionResponse(view.id(), view.code(), view.description()))
                .toList();
    }

    private static UserResponse toUser(IdentityMgtService.UserView view) {
        return new UserResponse(view.id(), view.username(), view.email(), view.status(),
                view.issuer(), view.subject(), view.createdAt(), view.roles(), view.userType());
    }

    private static RoleResponse toRole(IdentityMgtService.RoleView view) {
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
            Instant createdAt, List<String> roles, String userType) {
    }

    public record RoleResponse(long id, String code, String name, List<String> permissionCodes, long userCount) {
    }

    public record PermissionResponse(long id, String code, String description) {
    }
}
