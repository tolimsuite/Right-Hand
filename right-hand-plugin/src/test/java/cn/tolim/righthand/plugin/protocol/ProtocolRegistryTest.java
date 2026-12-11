package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolRegistryTest {

    private static final String SHA = "a".repeat(64);
    private static final String OTHER_SHA = "b".repeat(64);

    private final ProtocolRegistry registry = new ProtocolRegistry();

    @Test
    void registersDisabledManifestsWithoutActivatingThem() {
        ProtocolManifest registered = registry.register(manifest("canvas-bridge", "1.0.0", SHA, false));

        assertFalse(registered.enabled());
        assertEquals(Optional.empty(), registry.find("canvas-bridge"));
        assertEquals(List.of(registered), registry.list());
    }

    @Test
    void registersEnabledManifestsAsTheActiveVersion() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, true));

        assertEquals(Optional.of(manifest("canvas-bridge", "1.0.0", SHA, true)), registry.find("canvas-bridge"));
    }

    @Test
    void treatsARegistrationOfTheSameVersionAndChecksumAsIdempotent() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, true));

        ProtocolManifest repeated = registry.register(manifest("canvas-bridge", "1.0.0", SHA, false));

        assertTrue(repeated.enabled());
        assertEquals(1, registry.list().size());
    }

    @Test
    void rejectsARegistrationThatChangesAnInstalledVersion() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, false));

        assertEquals(PluginErrorCode.PROTOCOL_DUPLICATE,
                assertThrows(BizException.class,
                        () -> registry.register(manifest("canvas-bridge", "1.0.0", OTHER_SHA, false))).errorCode());
    }

    @Test
    void enablingAVersionDeactivatesThePreviousOne() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, true));
        registry.register(manifest("canvas-bridge", "2.0.0", OTHER_SHA, true));

        List<ProtocolManifest> listed = registry.list();

        assertEquals(List.of(manifest("canvas-bridge", "2.0.0", OTHER_SHA, true),
                manifest("canvas-bridge", "1.0.0", SHA, false)), listed);
        assertEquals(Optional.of(manifest("canvas-bridge", "2.0.0", OTHER_SHA, true)),
                registry.find("canvas-bridge"));
    }

    @Test
    void enableSwitchesTheActiveVersion() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, false));
        registry.register(manifest("canvas-bridge", "2.0.0", OTHER_SHA, true));

        ProtocolManifest enabled = registry.enable("canvas-bridge", "1.0.0");

        assertTrue(enabled.enabled());
        assertEquals(List.of(manifest("canvas-bridge", "2.0.0", OTHER_SHA, false),
                manifest("canvas-bridge", "1.0.0", SHA, true)), registry.list());
    }

    @Test
    void rejectsEnablingAnUnknownProtocolOrVersion() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, false));

        assertEquals(PluginErrorCode.PROTOCOL_NOT_FOUND,
                assertThrows(BizException.class, () -> registry.enable("unknown", "1.0.0")).errorCode());
        assertEquals(PluginErrorCode.PROTOCOL_NOT_FOUND,
                assertThrows(BizException.class, () -> registry.enable("canvas-bridge", "9.9.9")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> registry.enable("Canvas Bridge", "1.0.0")).errorCode());
    }

    @Test
    void disableDeactivatesOnlyTheActiveVersion() {
        registry.register(manifest("canvas-bridge", "1.0.0", SHA, true));

        ProtocolManifest disabled = registry.disable("canvas-bridge", "1.0.0");

        assertFalse(disabled.enabled());
        assertEquals(Optional.empty(), registry.find("canvas-bridge"));
        assertEquals(PluginErrorCode.PROTOCOL_STATE_CONFLICT,
                assertThrows(BizException.class, () -> registry.disable("canvas-bridge", "1.0.0")).errorCode());
        assertEquals(PluginErrorCode.PROTOCOL_NOT_FOUND,
                assertThrows(BizException.class, () -> registry.disable("canvas-bridge", "9.9.9")).errorCode());
    }

    @Test
    void listsVersionsNewestFirstAcrossProtocols() {
        registry.register(manifest("zeta", "1.0.0", SHA, false));
        registry.register(manifest("alpha", "1.0.0", SHA, false));
        registry.register(manifest("alpha", "2.0.0", OTHER_SHA, false));

        assertEquals(List.of(manifest("alpha", "2.0.0", OTHER_SHA, false),
                        manifest("alpha", "1.0.0", SHA, false),
                        manifest("zeta", "1.0.0", SHA, false)),
                registry.list());
    }

    @Test
    void rejectsInvalidLookups() {
        assertThrows(BizException.class, () -> registry.find("../evil"));
        assertThrows(BizException.class, () -> registry.register(null));
    }

    private static ProtocolManifest manifest(String name, String version, String sha256, boolean enabled) {
        return new ProtocolManifest(name, version, sha256, enabled);
    }
}
