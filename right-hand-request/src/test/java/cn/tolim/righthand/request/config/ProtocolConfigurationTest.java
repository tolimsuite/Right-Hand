package cn.tolim.righthand.request.config;

import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolManifest;
import cn.tolim.righthand.plugin.protocol.ProtocolRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProtocolConfigurationTest {

    private final ProtocolConfiguration configuration = new ProtocolConfiguration();

    @TempDir
    private Path root;

    @Test
    void registryStartsEmptyWhenNoPackageIsInstalled() {
        PluginPackageStore store = configuration.pluginPackageStore(root.toString());

        ProtocolRegistry registry = configuration.protocolRegistry(store);

        assertEquals(List.of(), registry.list());
    }

    @Test
    void registryHydratesTheInstalledPackagesAtStartup() {
        PluginPackageStore store = configuration.pluginPackageStore(root.toString());
        byte[] source = "package".getBytes(StandardCharsets.UTF_8);
        String sha256 = sha256(source);
        store.install("canvas-bridge", "1.0.0", sha256, source);

        ProtocolRegistry registry = configuration.protocolRegistry(store);

        List<ProtocolManifest> manifests = registry.list();
        assertEquals(1, manifests.size());
        assertEquals("canvas-bridge", manifests.getFirst().name());
        assertEquals("1.0.0", manifests.getFirst().version());
        assertEquals(sha256, manifests.getFirst().sha256Source());
    }

    private static String sha256(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void packageStoreStartsWithoutReadingTheDisk() {
        PluginPackageStore store = configuration.pluginPackageStore(root.toString());

        assertEquals(List.of(), store.list());
    }
}
