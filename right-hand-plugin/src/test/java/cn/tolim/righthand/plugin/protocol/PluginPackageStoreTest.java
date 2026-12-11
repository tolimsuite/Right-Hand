package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginPackageStoreTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final byte[] SOURCE = "protocol source v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_SOURCE = "protocol source v2".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path root;

    private final MutableClock clock = new MutableClock(NOW);
    private PluginPackageStore store;

    @BeforeEach
    void setUp() {
        store = new PluginPackageStore(root, clock);
    }

    @Test
    void installWritesTheManifestAndTheSource() throws IOException {
        ProtocolManifest installed = store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertFalse(installed.enabled());
        assertEquals("canvas-bridge", installed.name());
        assertEquals("1.0.0", installed.version());
        assertEquals(sha256(SOURCE), installed.sha256Source());
        Path packageDir = root.resolve("canvas-bridge").resolve("1.0.0");
        assertArrayEquals(SOURCE, Files.readAllBytes(packageDir.resolve("source.bin")));
        String manifest = Files.readString(packageDir.resolve("protocol.json"), StandardCharsets.UTF_8);
        assertTrue(manifest.contains("\"name\":\"canvas-bridge\""));
        assertTrue(manifest.contains("\"version\":\"1.0.0\""));
        assertTrue(manifest.contains("\"sha256\":\"" + sha256(SOURCE) + "\""));
        assertTrue(manifest.contains("\"installedAt\":" + NOW.toEpochMilli()));
        assertEquals(List.of(installed), store.list());
    }

    @Test
    void installAcceptsAnUppercaseChecksum() {
        ProtocolManifest installed = store.install("canvas-bridge", "1.0.0", sha256(SOURCE).toUpperCase(), SOURCE);

        assertEquals(sha256(SOURCE), installed.sha256Source());
    }

    @Test
    void installRejectsAChecksumMismatch() throws IOException {
        assertEquals(PluginErrorCode.PACKAGE_CHECKSUM_MISMATCH,
                assertThrows(BizException.class,
                        () -> store.install("canvas-bridge", "1.0.0", sha256(OTHER_SOURCE), SOURCE)).errorCode());
        assertFalse(Files.exists(root.resolve("canvas-bridge")));
    }

    @Test
    void installTreatsARedeliveryOfTheSameVersionAndContentAsIdempotent() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);
        store.enable("canvas-bridge", "1.0.0");

        ProtocolManifest reinstalled = store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertTrue(reinstalled.enabled());
        assertEquals(1, store.list().size());
    }

    @Test
    void installRejectsADifferentContentForAnInstalledVersion() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertEquals(PluginErrorCode.PACKAGE_VERSION_CONFLICT,
                assertThrows(BizException.class,
                        () -> store.install("canvas-bridge", "1.0.0", sha256(OTHER_SOURCE), OTHER_SOURCE))
                        .errorCode());
    }

    @Test
    void installRejectsPathTraversalNamesAndVersions() throws IOException {
        assertThrows(BizException.class, () -> store.install("../evil", "1.0.0", sha256(SOURCE), SOURCE));
        assertThrows(BizException.class, () -> store.install("bridge/nested", "1.0.0", sha256(SOURCE), SOURCE));
        assertThrows(BizException.class, () -> store.install("bridge", "1.0.0/../../evil", sha256(SOURCE), SOURCE));
        assertEquals(0, entries(root));
    }

    @Test
    void listReturnsAnEmptyResultBeforeAnythingIsInstalled() {
        assertEquals(List.of(), store.list());
        assertEquals(List.of(), new PluginPackageStore(root.resolve("missing"), clock).list());
    }

    @Test
    void listReportsNewestVersionsFirst() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);
        store.install("canvas-bridge", "2.0.0", sha256(OTHER_SOURCE), OTHER_SOURCE);
        store.install("alpha", "1.0.0", sha256(SOURCE), SOURCE);

        List<String> coordinates = store.list().stream()
                .map(manifest -> manifest.name() + "@" + manifest.version())
                .toList();

        assertEquals(List.of("alpha@1.0.0", "canvas-bridge@2.0.0", "canvas-bridge@1.0.0"), coordinates);
    }

    @Test
    void enablePersistsTheActiveVersionAndDisablesTheOthers() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);
        store.install("canvas-bridge", "2.0.0", sha256(OTHER_SOURCE), OTHER_SOURCE);

        store.enable("canvas-bridge", "1.0.0");
        clock.advance(Duration.ofSeconds(1));
        store.enable("canvas-bridge", "2.0.0");

        List<ProtocolManifest> reloaded = new PluginPackageStore(root, clock).list();
        assertEquals(List.of(new ProtocolManifest("canvas-bridge", "2.0.0", sha256(OTHER_SOURCE), true),
                new ProtocolManifest("canvas-bridge", "1.0.0", sha256(SOURCE), false)), reloaded);
    }

    @Test
    void enableRejectsAnUnknownPackageOrVersion() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertEquals(PluginErrorCode.PACKAGE_NOT_FOUND,
                assertThrows(BizException.class, () -> store.enable("unknown", "1.0.0")).errorCode());
        assertEquals(PluginErrorCode.PACKAGE_NOT_FOUND,
                assertThrows(BizException.class, () -> store.enable("canvas-bridge", "9.9.9")).errorCode());
    }

    @Test
    void rollbackRestoresThePreviouslyEnabledVersion() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);
        store.install("canvas-bridge", "2.0.0", sha256(OTHER_SOURCE), OTHER_SOURCE);
        store.enable("canvas-bridge", "1.0.0");
        clock.advance(Duration.ofSeconds(1));
        store.enable("canvas-bridge", "2.0.0");
        clock.advance(Duration.ofSeconds(1));

        ProtocolManifest rolledBack = store.rollback("canvas-bridge");

        assertEquals("1.0.0", rolledBack.version());
        assertTrue(rolledBack.enabled());
        assertTrue(store.find("canvas-bridge", "1.0.0").enabled());
        assertFalse(store.find("canvas-bridge", "2.0.0").enabled());
    }

    @Test
    void rollbackRequiresAnEnabledVersionWithHistory() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertEquals(PluginErrorCode.PACKAGE_ROLLBACK_UNAVAILABLE,
                assertThrows(BizException.class, () -> store.rollback("canvas-bridge")).errorCode());

        store.enable("canvas-bridge", "1.0.0");
        assertEquals(PluginErrorCode.PACKAGE_ROLLBACK_UNAVAILABLE,
                assertThrows(BizException.class, () -> store.rollback("canvas-bridge")).errorCode());

        assertEquals(PluginErrorCode.PACKAGE_NOT_FOUND,
                assertThrows(BizException.class, () -> store.rollback("unknown")).errorCode());
    }

    @Test
    void findReturnsTheInstalledManifestOrFails() {
        store.install("canvas-bridge", "1.0.0", sha256(SOURCE), SOURCE);

        assertEquals(new ProtocolManifest("canvas-bridge", "1.0.0", sha256(SOURCE), false),
                store.find("canvas-bridge", "1.0.0"));
        assertEquals(PluginErrorCode.PACKAGE_NOT_FOUND,
                assertThrows(BizException.class, () -> store.find("canvas-bridge", "2.0.0")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> store.find("../evil", "1.0.0")).errorCode());
    }

    @Test
    void reportsCorruptedManifestsAsStorageFailures() throws IOException {
        Path packageDir = Files.createDirectories(root.resolve("canvas-bridge").resolve("1.0.0"));
        Files.writeString(packageDir.resolve("protocol.json"), "not-json", StandardCharsets.UTF_8);

        assertEquals(PluginErrorCode.PACKAGE_IO_FAILED,
                assertThrows(BizException.class, store::list).errorCode());
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(BizException.class, () -> new PluginPackageStore(null, clock));
        assertThrows(BizException.class, () -> new PluginPackageStore(root, null));
    }

    private static long entries(Path directory) throws IOException {
        try (Stream<Path> children = Files.list(directory)) {
            return children.count();
        }
    }

    private static String sha256(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
