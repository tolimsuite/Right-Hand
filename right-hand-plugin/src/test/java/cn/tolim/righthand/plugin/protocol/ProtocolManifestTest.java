package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolManifestTest {

    private static final String SHA = "a".repeat(64);

    @Test
    void buildsAValidatedManifest() {
        ProtocolManifest manifest = new ProtocolManifest("canvas-bridge", "1.2.3", SHA, false);

        assertEquals("canvas-bridge", manifest.name());
        assertEquals("1.2.3", manifest.version());
        assertEquals(SHA, manifest.sha256Source());
        assertFalse(manifest.enabled());
        assertTrue(manifest.withEnabled(true).enabled());
        assertEquals(new ProtocolManifest("canvas-bridge", "1.2.3", SHA, true), manifest.withEnabled(true));
        assertEquals(manifest.withEnabled(true).hashCode(), manifest.withEnabled(true).hashCode());
        assertFalse(manifest.toString().isBlank());
    }

    @Test
    void rejectsInvalidCoordinatesAndChecksums() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new ProtocolManifest("Canvas Bridge", "1.0.0", SHA, false)).errorCode());
        assertThrows(BizException.class, () -> new ProtocolManifest("../evil", "1.0.0", SHA, false));
        assertThrows(BizException.class, () -> new ProtocolManifest("bridge", "1.0/2", SHA, false));
        assertThrows(BizException.class, () -> new ProtocolManifest("bridge", "latest", SHA, false));
        assertThrows(BizException.class, () -> new ProtocolManifest("bridge", "1.0.0", "abc", false));
        assertThrows(BizException.class, () -> new ProtocolManifest("bridge", "1.0.0", null, false));
    }

    @Test
    void ordersVersionsSemantically() {
        assertTrue(ProtocolManifest.compareVersions("1.0.0", "1.0.1") < 0);
        assertTrue(ProtocolManifest.compareVersions("1.0.0", "1.10.0") < 0);
        assertTrue(ProtocolManifest.compareVersions("2.0.0", "1.9.9") > 0);
        assertEquals(0, ProtocolManifest.compareVersions("1.0", "1.0.0"));
        assertTrue(ProtocolManifest.compareVersions("1.0.0-rc1", "1.0.0") < 0);
        assertTrue(ProtocolManifest.compareVersions("1.0.0-beta", "1.0.0-rc1") < 0);
        assertTrue(ProtocolManifest.compareVersions("1.0.0", "1.0.0-rc1") > 0);
    }

    @Test
    void comparesByNameThenVersion() {
        assertTrue(new ProtocolManifest("alpha", "1.0.0", SHA, false)
                .compareTo(new ProtocolManifest("beta", "1.0.0", SHA, false)) < 0);
        assertTrue(new ProtocolManifest("alpha", "2.0.0", SHA, false)
                .compareTo(new ProtocolManifest("alpha", "1.0.0", SHA, false)) > 0);

        List<ProtocolManifest> manifests = List.of(
                new ProtocolManifest("beta", "1.0.0", SHA, false),
                new ProtocolManifest("alpha", "1.0.0", SHA, false),
                new ProtocolManifest("alpha", "2.0.0", SHA, false));
        Comparator<ProtocolManifest> newestFirst = ProtocolManifest.LIST_ORDER;

        assertEquals(List.of(new ProtocolManifest("alpha", "2.0.0", SHA, false),
                        new ProtocolManifest("alpha", "1.0.0", SHA, false),
                        new ProtocolManifest("beta", "1.0.0", SHA, false)),
                manifests.stream().sorted(newestFirst).toList());
    }
}
