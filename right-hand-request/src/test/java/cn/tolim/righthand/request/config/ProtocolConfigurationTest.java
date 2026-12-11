package cn.tolim.righthand.request.config;

import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ProtocolConfigurationTest {

    private final ProtocolConfiguration configuration = new ProtocolConfiguration();

    @TempDir
    private Path root;

    @Test
    void registryStartsEmpty() {
        assertNotNull(configuration.protocolRegistry());
        assertEquals(List.of(), configuration.protocolRegistry().list());
    }

    @Test
    void packageStoreStartsWithoutReadingTheDisk() {
        PluginPackageStore store = configuration.pluginPackageStore(root.toString());

        assertEquals(List.of(), store.list());
    }
}
