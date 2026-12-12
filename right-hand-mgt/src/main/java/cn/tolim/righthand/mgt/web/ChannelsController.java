package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelModelConfiguration;
import cn.tolim.righthand.plugin.channel.ChannelAdminService;
import cn.tolim.righthand.request.dto.ChannelDetailView;
import cn.tolim.righthand.request.dto.ChannelModelConfigView;
import cn.tolim.righthand.request.dto.ChannelModelRequest;
import cn.tolim.righthand.request.dto.ChannelModelView;
import cn.tolim.righthand.request.dto.ChannelModelsView;
import cn.tolim.righthand.request.dto.ChannelSaveRequest;
import cn.tolim.righthand.request.dto.ChannelUpdateRequest;
import cn.tolim.righthand.request.dto.ChannelView;
import cn.tolim.righthand.request.dto.ChannelsView;
import cn.tolim.righthand.request.channel.AsyncChannelGatewayHolder;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CHANNELS)
public class ChannelsController {

    private final ChannelGatewayHolder channelGatewayHolder;
    private final AsyncChannelGatewayHolder asyncChannelGatewayHolder;
    private final ChannelAdminService channelAdminService;

    public ChannelsController(ChannelGatewayHolder channelGatewayHolder,
                              AsyncChannelGatewayHolder asyncChannelGatewayHolder,
                              ChannelAdminService channelAdminService) {
        this.channelGatewayHolder = Validate.notNull(channelGatewayHolder, "channelGatewayHolder");
        this.asyncChannelGatewayHolder = Validate.notNull(asyncChannelGatewayHolder, "asyncChannelGatewayHolder");
        this.channelAdminService = Validate.notNull(channelAdminService, "channelAdminService");
    }

    @GetMapping
    public ChannelsView list() {
        return view(channelAdminService.list());
    }

    @PostMapping("/reload")
    public ChannelsView reload() {
        refreshGateways();
        return view(channelAdminService.list());
    }

    @GetMapping("/{channelId}")
    public ChannelDetailView find(@PathVariable("channelId") String channelId) {
        return detail(channelAdminService.find(Id.of(channelId)));
    }

    @GetMapping("/{channelId}/models")
    public ChannelModelsView models(@PathVariable("channelId") String channelId) {
        return new ChannelModelsView(detail(channelAdminService.find(Id.of(channelId))).models());
    }

    @PostMapping
    public ResponseEntity<ChannelDetailView> create(@Valid @RequestBody ChannelSaveRequest request) {
        ChannelConfiguration created = channelAdminService.create(new ChannelAdminService.ChannelDraft(
                request.name(), Boolean.TRUE.equals(request.enabled()), drafts(request.models())));
        refreshGateways();
        return ResponseEntity.created(URI.create(ApiRoutes.CHANNELS + "/" + created.channelId().value()))
                .body(detail(created));
    }

    @PutMapping("/{channelId}")
    public ChannelDetailView update(@PathVariable("channelId") String channelId,
                                    @Valid @RequestBody ChannelUpdateRequest request) {
        ChannelConfiguration updated = channelAdminService.update(Id.of(channelId),
                new ChannelAdminService.ChannelDraft(request.name(), true, drafts(request.models())));
        refreshGateways();
        return detail(updated);
    }

    @PostMapping("/{channelId}/enable")
    public ChannelDetailView enable(@PathVariable("channelId") String channelId) {
        return toggle(channelId, true);
    }

    @PostMapping("/{channelId}/disable")
    public ChannelDetailView disable(@PathVariable("channelId") String channelId) {
        return toggle(channelId, false);
    }

    @DeleteMapping("/{channelId}")
    public ResponseEntity<Void> delete(@PathVariable("channelId") String channelId) {
        channelAdminService.delete(Id.of(channelId));
        refreshGateways();
        return ResponseEntity.noContent().build();
    }

    private ChannelDetailView toggle(String channelId, boolean enabled) {
        ChannelConfiguration updated = channelAdminService.setEnabled(Id.of(channelId), enabled);
        refreshGateways();
        return detail(updated);
    }

    private void refreshGateways() {
        channelGatewayHolder.refresh();
        asyncChannelGatewayHolder.refresh();
    }

    private static List<ChannelAdminService.ModelDraft> drafts(List<ChannelModelRequest> models) {
        return models.stream()
                .map(model -> new ChannelAdminService.ModelDraft(model.modelId(),
                        ChannelCapability.fromCode(model.capability()), model.baseUrl(), model.apiKey()))
                .toList();
    }

    static ChannelDetailView detail(ChannelConfiguration channel) {
        return new ChannelDetailView(channel.channelId().value(), channel.name(), channel.enabled(),
                channel.models().stream().map(ChannelsController::modelView).toList());
    }

    private static ChannelModelConfigView modelView(ChannelModelConfiguration model) {
        return new ChannelModelConfigView(model.modelId(), model.capability().code(), model.baseUrl(),
                model.apiKeyCiphertext() != null);
    }

    private static ChannelsView view(List<ChannelConfiguration> channels) {
        return new ChannelsView(channels.stream()
                .map(channel -> new ChannelView(channel.channelId().value(), channel.name(), channel.enabled(),
                        channel.models().stream()
                                .map(model -> new ChannelModelView(model.modelId(), model.capability().code()))
                                .toList()))
                .toList());
    }
}
