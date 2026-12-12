package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolManifest;
import cn.tolim.righthand.plugin.protocol.ProtocolRegistry;
import cn.tolim.righthand.request.dto.PluginInstallRequest;
import cn.tolim.righthand.request.dto.PluginPageView;
import cn.tolim.righthand.request.dto.PluginView;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Base64;
import java.util.List;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.PLUGINS)
public class PluginController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final PluginPackageStore packageStore;
    private final ProtocolRegistry registry;

    public PluginController(PluginPackageStore packageStore, ProtocolRegistry registry) {
        this.packageStore = Validate.notNull(packageStore, "packageStore");
        this.registry = Validate.notNull(registry, "registry");
    }

    @Operation(summary = "安装插件")
    @PostMapping
    public ResponseEntity<PluginView> install(@Valid @RequestBody PluginInstallRequest request) {
        ProtocolManifest manifest = packageStore.install(request.name(), request.version(), request.sha256(),
                decodeSource(request.sourceBase64()));
        registry.register(manifest);
        return ResponseEntity.created(URI.create(ApiRoutes.PLUGINS + "/" + manifest.name() + "/"
                        + manifest.version()))
                .body(toView(manifest));
    }

    @Operation(summary = "分页查询插件列表")
    @GetMapping
    public PluginPageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                               @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest pageRequest = PageRequest.of(parseNumber(page, "page"), parseNumber(size, "size"));
        List<ProtocolManifest> manifests = packageStore.list();
        long offset = pageRequest.offset();
        List<ProtocolManifest> items = offset >= manifests.size() ? List.of()
                : manifests.subList((int) offset, Math.min((int) offset + pageRequest.size(), manifests.size()));
        PageResponse<ProtocolManifest> found = PageResponse.of(items, manifests.size(), pageRequest);
        return new PluginPageView(found.items().stream().map(PluginController::toView).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询插件详情")
    @GetMapping("/{name}/{version}")
    public PluginView find(@PathVariable("name") String name, @PathVariable("version") String version) {
        return toView(packageStore.find(name, version));
    }

    private static byte[] decodeSource(String sourceBase64) {
        try {
            return Base64.getDecoder().decode(sourceBase64);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "sourceBase64");
        }
    }

    private static int parseNumber(String raw, String field) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static PluginView toView(ProtocolManifest manifest) {
        return new PluginView(manifest.name(), manifest.version(), manifest.sha256Source(), manifest.enabled());
    }
}
