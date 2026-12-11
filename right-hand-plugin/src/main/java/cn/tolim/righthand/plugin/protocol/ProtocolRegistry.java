package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ProtocolRegistry {

    private final Map<String, Map<String, ProtocolManifest>> protocols = new HashMap<>();

    public synchronized ProtocolManifest register(ProtocolManifest manifest) {
        Validate.notNull(manifest, "manifest");
        Map<String, ProtocolManifest> versions = protocols.computeIfAbsent(manifest.name(),
                name -> new LinkedHashMap<>());
        ProtocolManifest existing = versions.get(manifest.version());
        if (existing != null && !existing.sha256Source().equals(manifest.sha256Source())) {
            throw new BizException(PluginErrorCode.PROTOCOL_DUPLICATE,
                    manifest.name() + "@" + manifest.version());
        }
        boolean enabled = manifest.enabled() || (existing != null && existing.enabled());
        ProtocolManifest stored = manifest.withEnabled(enabled);
        if (enabled) {
            disableOthers(versions, manifest.version());
        }
        versions.put(manifest.version(), stored);
        return stored;
    }

    public synchronized Optional<ProtocolManifest> find(String name) {
        Validate.matches(name, "name", ProtocolManifest.NAME_PATTERN);
        Map<String, ProtocolManifest> versions = protocols.get(name);
        if (versions == null) {
            return Optional.empty();
        }
        return versions.values().stream().filter(ProtocolManifest::enabled).findFirst();
    }

    public synchronized List<ProtocolManifest> list() {
        return protocols.values().stream()
                .flatMap(versions -> versions.values().stream())
                .sorted(ProtocolManifest.LIST_ORDER)
                .toList();
    }

    public synchronized ProtocolManifest enable(String name, String version) {
        Map<String, ProtocolManifest> versions = requireVersions(name, version);
        ProtocolManifest target = versions.get(version);
        if (target == null) {
            throw new BizException(PluginErrorCode.PROTOCOL_NOT_FOUND, name + "@" + version);
        }
        disableOthers(versions, version);
        ProtocolManifest enabled = target.withEnabled(true);
        versions.put(version, enabled);
        return enabled;
    }

    public synchronized ProtocolManifest disable(String name, String version) {
        Map<String, ProtocolManifest> versions = requireVersions(name, version);
        ProtocolManifest target = versions.get(version);
        if (target == null) {
            throw new BizException(PluginErrorCode.PROTOCOL_NOT_FOUND, name + "@" + version);
        }
        if (!target.enabled()) {
            throw new BizException(PluginErrorCode.PROTOCOL_STATE_CONFLICT, name + "@" + version);
        }
        ProtocolManifest disabled = target.withEnabled(false);
        versions.put(version, disabled);
        return disabled;
    }

    private Map<String, ProtocolManifest> requireVersions(String name, String version) {
        Validate.matches(name, "name", ProtocolManifest.NAME_PATTERN);
        Validate.matches(version, "version", ProtocolManifest.VERSION_PATTERN);
        Map<String, ProtocolManifest> versions = protocols.get(name);
        if (versions == null) {
            throw new BizException(PluginErrorCode.PROTOCOL_NOT_FOUND, name + "@" + version);
        }
        return versions;
    }

    private static void disableOthers(Map<String, ProtocolManifest> versions, String enabledVersion) {
        for (Map.Entry<String, ProtocolManifest> entry : versions.entrySet()) {
            if (!entry.getKey().equals(enabledVersion) && entry.getValue().enabled()) {
                entry.setValue(entry.getValue().withEnabled(false));
            }
        }
    }
}
