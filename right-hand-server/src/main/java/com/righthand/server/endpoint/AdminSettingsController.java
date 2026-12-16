package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminSettingService;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/settings")
public class AdminSettingsController {
    private final AdminSettingService settingService;
    private final IdentityService identityService;

    public AdminSettingsController(AdminSettingService settingService, IdentityService identityService) {
        this.settingService = settingService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<SettingResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(settingService.list(keyword, page, size), AdminSettingsController::toResponse);
    }

    @GetMapping("/{key}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public SettingResponse get(@PathVariable String key) {
        return toResponse(settingService.get(key));
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public SettingResponse put(@PathVariable String key, @Valid @RequestBody PutSettingRequest request) {
        return toResponse(settingService.put(
                key, request.value(), request.description(), identityService.currentPrincipal().id()));
    }

    @DeleteMapping("/{key}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String key) {
        settingService.delete(key);
    }

    private static SettingResponse toResponse(AdminSettingService.SettingView view) {
        return new SettingResponse(view.id(), view.key(), view.value(), view.description(),
                view.updatedBy(), view.updatedAt());
    }

    public record PutSettingRequest(
            @NotNull @Size(max = 1000000) String value,
            @Size(max = 500) String description) {
    }

    public record SettingResponse(
            Long id, String key, String value, String description, Long updatedBy, Instant updatedAt) {
    }
}
