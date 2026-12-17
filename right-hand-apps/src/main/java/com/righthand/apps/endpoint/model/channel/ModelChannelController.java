package com.righthand.apps.endpoint.model.channel;

import com.righthand.model.service.channel.ModelChannelService;
import com.righthand.model.service.channel.ModelChannelService.ChannelView;
import com.righthand.model.service.channel.ModelChannelService.RouteResolutionView;
import com.righthand.model.service.channel.ModelChannelService.RoutingSettingsView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.constraints.Max;
import java.net.URI;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class ModelChannelController {
    private final ModelChannelService service;

    public ModelChannelController(ModelChannelService service) {
        this.service = service;
    }

    @GetMapping("/model-channels")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ChannelView> listChannels(
            @RequestParam(required = false) Long modelId,
            @RequestParam(required = false) Long providerId,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listChannels(modelId, providerId, enabled, page, size), view -> view);
    }

    @PostMapping("/model-channels")
    @PreAuthorize("hasAuthority('model:channel:manage')")
    public ResponseEntity<ChannelView> createChannel(@Valid @RequestBody SaveChannelRequest request) {
        ChannelView view = service.createChannel(toCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/model-channels/{channelId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ChannelView getChannel(@PathVariable long channelId) {
        return service.getChannel(channelId);
    }

    @PutMapping("/model-channels/{channelId}")
    @PreAuthorize("hasAuthority('model:channel:manage')")
    public ChannelView updateChannel(@PathVariable long channelId, @Valid @RequestBody SaveChannelRequest request) {
        return service.updateChannel(channelId, toCommand(request));
    }

    @PutMapping("/model-channels/{channelId}/status")
    @PreAuthorize("hasAuthority('model:channel:manage')")
    public ChannelView changeChannelStatus(@PathVariable long channelId, @Valid @RequestBody EnabledRequest request) {
        return service.changeChannelStatus(channelId, Boolean.TRUE.equals(request.enabled()));
    }

    @DeleteMapping("/model-channels/{channelId}")
    @PreAuthorize("hasAuthority('model:channel:manage')")
    public ResponseEntity<Void> deleteChannel(@PathVariable long channelId) {
        service.deleteChannel(channelId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/model-routing/settings")
    @PreAuthorize("hasAuthority('model:manage')")
    public RoutingSettingsView getRoutingSettings() {
        return service.getRoutingSettings();
    }

    @PutMapping("/model-routing/settings")
    @PreAuthorize("hasAuthority('model:channel:manage')")
    public RoutingSettingsView saveRoutingSettings(@Valid @RequestBody RoutingSettingsRequest request) {
        return service.saveRoutingSettings(request.defaultStrategy());
    }

    @GetMapping("/model-routing/resolve")
    @PreAuthorize("hasAuthority('model:manage')")
    public RouteResolutionView resolve(@RequestParam String modelCode) {
        return service.resolve(modelCode);
    }

    private static ModelChannelService.SaveChannelCommand toCommand(SaveChannelRequest request) {
        return new ModelChannelService.SaveChannelCommand(request.name(), request.providerId(), request.modelId(),
                request.protocol(), request.priority(), request.weight(), request.enabled(), request.strategy(),
                request.baseUrlOverride());
    }

    public record SaveChannelRequest(
            @NotBlank @Size(max = 128) String name,
            @NotNull @Positive Long providerId,
            @NotNull @Positive Long modelId,
            @Size(max = 64) String protocol,
            @Min(0) @Max(1000000) Integer priority,
            @Min(0) @Max(1000000) Integer weight,
            Boolean enabled,
            @Size(max = 24) String strategy,
            @Size(max = 512) String baseUrlOverride) {
    }

    public record EnabledRequest(@NotNull Boolean enabled) {
    }

    public record RoutingSettingsRequest(@NotBlank @Size(max = 24) String defaultStrategy) {
    }
}
