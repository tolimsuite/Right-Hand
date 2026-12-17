package com.righthand.apps.endpoint.notification;

import com.righthand.identity.service.IdentityService;
import com.righthand.notification.service.preference.ChannelPreferenceUpdate;
import com.righthand.notification.service.preference.NotificationPreferenceService;
import com.righthand.notification.service.preference.NotificationPreferenceView;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/notifications/preferences")
public class NotificationPreferenceController {
    private final NotificationPreferenceService preferenceService;
    private final IdentityService identityService;

    public NotificationPreferenceController(
            NotificationPreferenceService preferenceService, IdentityService identityService) {
        this.preferenceService = preferenceService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public NotificationPreferencesResponse getPreferences() {
        return toResponse(preferenceService.getPreferences(identityService.currentPrincipal()));
    }

    @PutMapping
    @PreAuthorize("isAuthenticated()")
    public NotificationPreferencesResponse updatePreferences(
            @Valid @RequestBody UpdateNotificationPreferencesRequest request) {
        List<ChannelPreferenceUpdate> updates = request.preferences().stream()
                .map(preference -> new ChannelPreferenceUpdate(preference.channel(), preference.enabled()))
                .toList();
        return toResponse(preferenceService.updatePreferences(
                identityService.currentPrincipal(), updates));
    }

    private static NotificationPreferencesResponse toResponse(
            List<NotificationPreferenceView> preferences) {
        return new NotificationPreferencesResponse(preferences.stream()
                .map(preference -> new NotificationPreferenceResponse(
                        preference.channel(), preference.enabled(), preference.updatedAt()))
                .toList());
    }

    public record UpdateNotificationPreferencesRequest(
            @NotNull @Size(min = 1, max = 16) List<@Valid ChannelPreferenceRequest> preferences) {
    }

    public record ChannelPreferenceRequest(
            @NotBlank @Size(max = 32) String channel, @NotNull Boolean enabled) {
    }

    public record NotificationPreferencesResponse(
            List<NotificationPreferenceResponse> preferences) {
    }

    public record NotificationPreferenceResponse(
            String channel, boolean enabled, Instant updatedAt) {
    }
}
