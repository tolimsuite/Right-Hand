package com.righthand.server.endpoint;

import com.righthand.compute.service.SceneAssistantAvailabilityView;
import com.righthand.compute.service.SceneAssistantSettingsService;
import com.righthand.compute.service.SceneAssistantSettingsView;
import com.righthand.compute.service.SceneAssistantUserSettingView;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/compute/scene-assistant")
public class SceneAssistantController {
    private final SceneAssistantSettingsService settingsService;
    private final IdentityService identityService;

    public SceneAssistantController(
            SceneAssistantSettingsService settingsService, IdentityService identityService) {
        this.settingsService = settingsService;
        this.identityService = identityService;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('compute:read')")
    public SceneAssistantSettingsView getGlobalSetting() {
        return settingsService.getGlobalSetting();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('compute:manage')")
    public SceneAssistantSettingsView updateGlobalSetting(
            @Valid @RequestBody GlobalSettingRequest request) {
        return settingsService.updateGlobalSetting(
                request.enabled(), request.poolCode(), identityService.currentPrincipal().id());
    }

    @GetMapping("/settings/me")
    @PreAuthorize("hasAuthority('compute:read')")
    public SceneAssistantUserSettingView getUserSetting() {
        return settingsService.getUserSetting(identityService.currentPrincipal().id());
    }

    @PutMapping("/settings/me")
    @PreAuthorize("hasAuthority('compute:read')")
    public SceneAssistantUserSettingView updateUserSetting(
            @Valid @RequestBody UserSettingRequest request) {
        return settingsService.updateUserSetting(
                identityService.currentPrincipal().id(), request.enabled());
    }

    @GetMapping("/availability")
    @PreAuthorize("hasAuthority('compute:read')")
    public SceneAssistantAvailabilityView availability() {
        return settingsService.availability(identityService.currentPrincipal().id());
    }

    public record GlobalSettingRequest(
            @NotNull Boolean enabled, @Size(max = 100) String poolCode) {
    }

    public record UserSettingRequest(@NotNull Boolean enabled) {
    }
}
