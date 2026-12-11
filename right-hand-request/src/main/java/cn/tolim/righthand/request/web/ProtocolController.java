package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolManifest;
import cn.tolim.righthand.plugin.protocol.ProtocolRegistry;
import cn.tolim.righthand.request.api.ProtocolEnableRequest;
import cn.tolim.righthand.request.api.ProtocolView;
import cn.tolim.righthand.request.api.ProtocolsView;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiRoutes.PROTOCOLS)
public class ProtocolController {

    private final ProtocolRegistry registry;
    private final PluginPackageStore packageStore;

    public ProtocolController(ProtocolRegistry registry, PluginPackageStore packageStore) {
        this.registry = Validate.notNull(registry, "registry");
        this.packageStore = Validate.notNull(packageStore, "packageStore");
    }

    @GetMapping
    public ProtocolsView list() {
        return new ProtocolsView(registry.list().stream().map(ProtocolController::toView).toList());
    }

    @PostMapping("/{name}/enable")
    public ProtocolView enable(@PathVariable("name") String name,
                               @Valid @RequestBody ProtocolEnableRequest request) {
        return toView(registry.register(packageStore.enable(name, request.version())));
    }

    @PostMapping("/{name}/rollback")
    public ProtocolView rollback(@PathVariable("name") String name) {
        return toView(registry.register(packageStore.rollback(name)));
    }

    static ProtocolView toView(ProtocolManifest manifest) {
        return new ProtocolView(manifest.name(), manifest.version(), manifest.sha256Source(), manifest.enabled());
    }
}
