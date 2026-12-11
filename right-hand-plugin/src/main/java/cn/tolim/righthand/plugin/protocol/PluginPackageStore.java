package cn.tolim.righthand.plugin.protocol;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.PluginErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class PluginPackageStore {

    private static final String PROTOCOL_FILE = "protocol.json";
    private static final String SOURCE_FILE = "source.bin";

    private final Path root;
    private final Clock clock;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PluginPackageStore(Path root, Clock clock) {
        this.root = Validate.notNull(root, "root").toAbsolutePath().normalize();
        this.clock = Validate.notNull(clock, "clock");
    }

    public synchronized ProtocolManifest install(String name, String version, String sha256, byte[] source) {
        Validate.notNull(source, "source");
        ProtocolManifest requested = new ProtocolManifest(name, version,
                Validate.notNull(sha256, "sha256").toLowerCase(Locale.ROOT), false);
        String actualSha256 = sha256Hex(source);
        if (!actualSha256.equals(requested.sha256Source())) {
            throw new BizException(PluginErrorCode.PACKAGE_CHECKSUM_MISMATCH,
                    requested.name() + "@" + requested.version());
        }
        Path versionDir = versionDir(requested.name(), requested.version());
        Path manifestFile = versionDir.resolve(PROTOCOL_FILE);
        if (Files.isRegularFile(manifestFile)) {
            StoredPackage existing = read(manifestFile);
            if (!existing.sha256().equals(actualSha256)) {
                throw new BizException(PluginErrorCode.PACKAGE_VERSION_CONFLICT,
                        requested.name() + "@" + requested.version());
            }
            return existing.manifest();
        }
        try {
            Files.createDirectories(versionDir);
            Files.write(versionDir.resolve(SOURCE_FILE), source);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.PACKAGE_IO_FAILED, exception);
        }
        write(manifestFile, new StoredPackage(requested.name(), requested.version(), actualSha256, false,
                clock.millis(), null));
        return read(manifestFile).manifest();
    }

    public synchronized ProtocolManifest find(String name, String version) {
        Validate.matches(name, "name", ProtocolManifest.NAME_PATTERN);
        Validate.matches(version, "version", ProtocolManifest.VERSION_PATTERN);
        Path manifestFile = versionDir(name, version).resolve(PROTOCOL_FILE);
        if (!Files.isRegularFile(manifestFile)) {
            throw new BizException(PluginErrorCode.PACKAGE_NOT_FOUND, name + "@" + version);
        }
        return read(manifestFile).manifest();
    }

    public synchronized List<ProtocolManifest> list() {
        List<ProtocolManifest> manifests = new ArrayList<>();
        for (StoredPackage stored : storedPackages()) {
            manifests.add(stored.manifest());
        }
        return manifests.stream().sorted(ProtocolManifest.LIST_ORDER).toList();
    }

    public synchronized ProtocolManifest enable(String name, String version) {
        Validate.matches(name, "name", ProtocolManifest.NAME_PATTERN);
        Validate.matches(version, "version", ProtocolManifest.VERSION_PATTERN);
        List<StoredPackage> packages = packagesOf(name);
        boolean found = false;
        for (StoredPackage stored : packages) {
            boolean shouldEnable = stored.version().equals(version);
            found |= shouldEnable;
            if (shouldEnable && !stored.enabled()) {
                write(manifestFile(name, stored.version()), stored.withEnabled(true, clock.millis()));
            } else if (!shouldEnable && stored.enabled()) {
                write(manifestFile(name, stored.version()), stored.withEnabled(false, stored.enabledAt()));
            }
        }
        if (!found) {
            throw new BizException(PluginErrorCode.PACKAGE_NOT_FOUND, name + "@" + version);
        }
        return read(manifestFile(name, version)).manifest();
    }

    public synchronized ProtocolManifest rollback(String name) {
        List<StoredPackage> packages = packagesOf(name);
        StoredPackage current = packages.stream()
                .filter(StoredPackage::enabled)
                .findFirst()
                .orElseThrow(() -> new BizException(PluginErrorCode.PACKAGE_ROLLBACK_UNAVAILABLE, name));
        StoredPackage previous = packages.stream()
                .filter(stored -> !stored.version().equals(current.version()))
                .filter(stored -> stored.enabledAt() != null)
                .max(Comparator.comparingLong(StoredPackage::enabledAt)
                        .thenComparing(StoredPackage::version, ProtocolManifest::compareVersions))
                .orElseThrow(() -> new BizException(PluginErrorCode.PACKAGE_ROLLBACK_UNAVAILABLE, name));
        return enable(name, previous.version());
    }

    private List<StoredPackage> storedPackages() {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<StoredPackage> packages = new ArrayList<>();
        for (Path pluginDir : directories(root)) {
            packages.addAll(packagesOf(pluginDir.getFileName().toString()));
        }
        return packages;
    }

    private List<StoredPackage> packagesOf(String name) {
        Path pluginDir = root.resolve(name);
        if (!Files.isDirectory(pluginDir)) {
            throw new BizException(PluginErrorCode.PACKAGE_NOT_FOUND, name);
        }
        List<StoredPackage> packages = new ArrayList<>();
        for (Path versionDir : directories(pluginDir)) {
            Path manifestFile = versionDir.resolve(PROTOCOL_FILE);
            if (Files.isRegularFile(manifestFile)) {
                packages.add(read(manifestFile));
            }
        }
        return packages;
    }

    private static List<Path> directories(Path parent) {
        try (Stream<Path> children = Files.list(parent)) {
            return children.filter(Files::isDirectory).sorted().toList();
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.PACKAGE_IO_FAILED, exception);
        }
    }

    private Path manifestFile(String name, String version) {
        return versionDir(name, version).resolve(PROTOCOL_FILE);
    }

    private Path versionDir(String name, String version) {
        return root.resolve(name).resolve(version);
    }

    private StoredPackage read(Path manifestFile) {
        try {
            return objectMapper.readValue(Files.readString(manifestFile, StandardCharsets.UTF_8),
                    StoredPackage.class);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.PACKAGE_IO_FAILED, exception);
        }
    }

    private void write(Path manifestFile, StoredPackage stored) {
        try {
            Files.writeString(manifestFile, objectMapper.writeValueAsString(stored), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.PACKAGE_IO_FAILED, exception);
        }
    }

    private static String sha256Hex(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private record StoredPackage(String name, String version, String sha256, boolean enabled, long installedAt,
                                 Long enabledAt) {

        ProtocolManifest manifest() {
            return new ProtocolManifest(name, version, sha256, enabled);
        }

        StoredPackage withEnabled(boolean nextEnabled, Long nextEnabledAt) {
            return new StoredPackage(name, version, sha256, nextEnabled, installedAt, nextEnabledAt);
        }
    }
}
