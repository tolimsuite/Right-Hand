package cn.tolim.righthand.application.core.upgrade.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialAssetsStatusVo;
import cn.tolim.righthand.application.core.upgrade.service.IOfficialAssetsService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class OfficialAssetsServiceImpl implements IOfficialAssetsService {

    private static final String ASSET_DIRECTORY = "right-hand";

    private static final String RECOMMENDED_ARCHIVE = "right-hand-official-assets_1.0.0-beta.2.tar.gz";

    private static final Pattern ARCHIVE_NAME_PATTERN =
            Pattern.compile("^right-hand-official-assets_[0-9A-Za-z._-]+\\.tar(?:\\.gz)?$");

    private static final long MAX_ARCHIVE_BYTES = 1024L * 1024L * 1024L;

    private static final long MAX_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L;

    private static final int MAX_ARCHIVE_ENTRIES = 10_000;

    private static final int MAX_CHECKSUM_BYTES = 2 * 1024 * 1024;

    private static final Pattern SHA256_PATTERN = Pattern.compile("^[0-9a-fA-F]{64}$");

    private final ReentrantLock installLock = new ReentrantLock();

    @Override
    public OfficialAssetsStatusVo getStatus() {
        Path targetDirectory =
                resolveConfiguredProfilePath().resolve(ASSET_DIRECTORY).normalize();
        DirectoryStats stats = readDirectoryStats(targetDirectory);
        return buildStatus(
                targetDirectory,
                stats.fileCount(),
                stats.totalBytes(),
                stats.fileCount() > 0 ? "官方资源已初始化" : "尚未初始化官方资源");
    }

    @Override
    public OfficialAssetsStatusVo install(MultipartFile file) {
        validateArchive(file);
        if (!installLock.tryLock()) {
            log.info(Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.1"));
        }

        Path stagingDirectory = null;
        try {
            Path profileDirectory = resolveProfileDirectory();
            stagingDirectory = Files.createTempDirectory(profileDirectory, ".official-assets-");
            Path stagedAssets = stagingDirectory.resolve(ASSET_DIRECTORY);
            Files.createDirectories(stagedAssets);

            ExtractionStats stats = extractAndVerify(file, stagedAssets);
            Path targetDirectory = resolveTargetDirectory();
            installMissingAssets(stagedAssets, targetDirectory);
            DirectoryStats installed = readDirectoryStats(targetDirectory);
            log.info(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.2",
                    stats.fileCount(),
                    installed.fileCount()));
            return buildStatus(targetDirectory, installed.fileCount(), installed.totalBytes(), "官方资源导入成功，已保留原有文件");
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.3"), e);
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.2"));
        } finally {
            deleteRecursivelyQuietly(stagingDirectory);
            installLock.unlock();
        }
    }

    private void validateArchive(MultipartFile file) {
        if (Objects.isNull(file) || file.isEmpty()) {
            log.info(Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.4"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.3"));
        }
        String originalName = StrUtil.trimToEmpty(file.getOriginalFilename());
        if (originalName.contains("/")
                || originalName.contains("\\")
                || !ARCHIVE_NAME_PATTERN.matcher(originalName).matches()) {
            log.info(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.5", originalName));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.4"));
        }
        if (file.getSize() <= 0 || file.getSize() > MAX_ARCHIVE_BYTES) {
            log.info(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.6", file.getSize()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.5"));
        }
    }

    private ExtractionStats extractAndVerify(MultipartFile file, Path stagedAssets) throws IOException {
        Map<String, String> expectedChecksums = new HashMap<>();
        Map<String, String> actualChecksums = new HashMap<>();
        long totalBytes = 0;
        int entryCount = 0;

        try (InputStream uploadStream = file.getInputStream();
                InputStream archiveStream = wrapCompression(uploadStream, file.getOriginalFilename());
                TarArchiveInputStream tarStream = new TarArchiveInputStream(archiveStream)) {
            TarArchiveEntry entry;
            while ((entry = tarStream.getNextTarEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.10"));
                }
                if (entry.isSymbolicLink()
                        || entry.isLink()
                        || entry.isCharacterDevice()
                        || entry.isBlockDevice()
                        || entry.isFIFO()) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.11"));
                }

                String entryName = normalizeEntryName(entry.getName());
                if (entryName.endsWith("/asset-checksums.txt") || Objects.equals(entryName, "asset-checksums.txt")) {
                    expectedChecksums.putAll(parseChecksums(readSmallEntry(tarStream, entry)));
                    continue;
                }

                String relativeAssetPath = extractAssetPath(entryName);
                if (Objects.isNull(relativeAssetPath)) {
                    continue;
                }
                Path target = resolveSafeTarget(stagedAssets, relativeAssetPath);
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                if (!entry.isFile() || entry.getSize() < 0) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.12"));
                }
                if (entry.getSize() > MAX_UNCOMPRESSED_BYTES - totalBytes) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.13"));
                }

                String checksumKey = "files/right-hand/" + relativeAssetPath;
                if (actualChecksums.containsKey(checksumKey)) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.14"));
                }
                Files.createDirectories(target.getParent());
                MessageDigest digest = newSha256();
                long copied = copyEntry(tarStream, target, digest);
                if (copied != entry.getSize()) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.15"));
                }
                totalBytes += copied;
                actualChecksums.put(checksumKey, HexFormat.of().formatHex(digest.digest()));
            }
        }

        if (expectedChecksums.isEmpty() || actualChecksums.isEmpty() || !expectedChecksums.equals(actualChecksums)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.7",
                    expectedChecksums.size(),
                    actualChecksums.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.6"));
        }
        return new ExtractionStats(actualChecksums.size(), totalBytes);
    }

    private InputStream wrapCompression(InputStream inputStream, String fileName) throws IOException {
        String normalizedName = StrUtil.trimToEmpty(fileName).toLowerCase();
        return normalizedName.endsWith(".tar.gz") ? new GzipCompressorInputStream(inputStream) : inputStream;
    }

    private byte[] readSmallEntry(TarArchiveInputStream tarStream, TarArchiveEntry entry) throws IOException {
        if (entry.getSize() < 0 || entry.getSize() > MAX_CHECKSUM_BYTES) {
            throw invalidArchive(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.16"));
        }
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream((int) entry.getSize());
        byte[] buffer = new byte[8192];
        int read;
        while ((read = tarStream.read(buffer)) != -1) {
            if (outputStream.size() + read > MAX_CHECKSUM_BYTES) {
                throw invalidArchive(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.16"));
            }
            outputStream.write(buffer, 0, read);
        }
        return outputStream.toByteArray();
    }

    private Map<String, String> parseChecksums(byte[] bytes) {
        Map<String, String> checksums = new HashMap<>();
        String content = new String(bytes, StandardCharsets.UTF_8);
        for (String line : content.replace("\r", "").split("\n")) {
            if (StrUtil.isBlank(line)) {
                continue;
            }
            int separator = line.indexOf("  ");
            if (separator <= 0) {
                throw invalidArchive(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.17"));
            }
            String checksum = line.substring(0, separator).trim().toLowerCase();
            String objectPath = normalizeEntryName(line.substring(separator + 2).trim());
            if (!SHA256_PATTERN.matcher(checksum).matches() || !objectPath.startsWith("files/right-hand/")) {
                throw invalidArchive(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.17"));
            }
            String previous = checksums.put(objectPath, checksum);
            if (Objects.nonNull(previous)) {
                throw invalidArchive(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.18"));
            }
        }
        return checksums;
    }

    private String extractAssetPath(String entryName) {
        String[] segments = entryName.split("/");
        int markerIndex = -1;
        for (int i = 0; i < segments.length - 1; i++) {
            if (Objects.equals("files", segments[i]) && Objects.equals("right-hand", segments[i + 1])) {
                markerIndex = i;
                break;
            }
        }
        if (markerIndex < 0 || markerIndex > 1 || markerIndex + 2 >= segments.length) {
            return null;
        }
        StringBuilder relative = new StringBuilder();
        for (int i = markerIndex + 2; i < segments.length; i++) {
            if (StrUtil.isBlank(segments[i]) || Objects.equals(".", segments[i]) || Objects.equals("..", segments[i])) {
                throw invalidArchive(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.19"));
            }
            if (relative.length() > 0) {
                relative.append('/');
            }
            relative.append(segments[i]);
        }
        return relative.toString();
    }

    private String normalizeEntryName(String entryName) {
        String normalized = StrUtil.trimToEmpty(entryName);
        if (StrUtil.isBlank(normalized) || normalized.startsWith("/") || normalized.contains("\\")) {
            throw invalidArchive(Messages.get("error.application_core.media.service.media_task_archive_service.1"));
        }
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        return normalized;
    }

    private Path resolveSafeTarget(Path stagedAssets, String relativeAssetPath) {
        Path target = stagedAssets.resolve(relativeAssetPath).normalize();
        if (!target.startsWith(stagedAssets)) {
            throw invalidArchive(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.19"));
        }
        return target;
    }

    private long copyEntry(TarArchiveInputStream tarStream, Path target, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long copied = 0;
        try (java.io.OutputStream outputStream = Files.newOutputStream(target)) {
            int read;
            while ((read = tarStream.read(buffer)) != -1) {
                copied += read;
                if (copied > MAX_UNCOMPRESSED_BYTES) {
                    throw invalidArchive(Messages.get(
                            "error.application_core.upgrade.service.impl.official_assets_service_impl.20"));
                }
                digest.update(buffer, 0, read);
                outputStream.write(buffer, 0, read);
            }
        }
        return copied;
    }

    private void installMissingAssets(Path stagedAssets, Path targetDirectory) throws IOException {
        if (Files.notExists(targetDirectory, LinkOption.NOFOLLOW_LINKS)) {
            moveDirectory(stagedAssets, targetDirectory);
            return;
        }

        List<Path> stagedEntries;
        try (var entries = Files.walk(stagedAssets)) {
            stagedEntries = entries.toList();
        }
        for (Path entry : stagedEntries) {
            Path destination = targetDirectory.resolve(stagedAssets.relativize(entry));
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)
                    && (Files.isDirectory(entry)
                            ? !Files.isDirectory(destination, LinkOption.NOFOLLOW_LINKS)
                            : !Files.isRegularFile(destination, LinkOption.NOFOLLOW_LINKS))) {
                throw new ServiceException(
                        Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.7"));
            }
        }
        for (Path entry : stagedEntries) {
            Path destination = targetDirectory.resolve(stagedAssets.relativize(entry));
            if (Files.isDirectory(entry)) {
                Files.createDirectories(destination);
            } else if (Files.notExists(destination, LinkOption.NOFOLLOW_LINKS)) {
                Files.createLink(destination, entry);
            }
        }
    }

    private void moveDirectory(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target);
        }
    }

    private DirectoryStats readDirectoryStats(Path directory) {
        if (!Files.isDirectory(directory) || Files.isSymbolicLink(directory)) {
            return new DirectoryStats(0, 0);
        }
        long[] stats = new long[2];
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile()) {
                        stats[0]++;
                        stats[1] += attributes.size();
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            return new DirectoryStats(stats[0], stats[1]);
        } catch (IOException e) {
            log.warn(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.8", directory));
            return new DirectoryStats(0, 0);
        }
    }

    private OfficialAssetsStatusVo buildStatus(Path targetDirectory, long fileCount, long totalBytes, String message) {
        OfficialAssetsStatusVo status = new OfficialAssetsStatusVo();
        status.setInitialized(fileCount > 0);
        status.setFileCount(fileCount);
        status.setTotalBytes(totalBytes);
        status.setTargetDirectory(targetDirectory.toString());
        status.setRecommendedArchiveName(RECOMMENDED_ARCHIVE);
        status.setMaxUploadBytes(MAX_ARCHIVE_BYTES);
        status.setManualCommand(buildManualCommand());
        status.setMessage(message);
        return status;
    }

    private String buildManualCommand() {
        return "sudo right-hand import-official-assets";
    }

    private Path resolveProfileDirectory() {
        Path directory = resolveConfiguredProfilePath();
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            log.error(
                    Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.9", directory),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.8"));
        }
        return directory;
    }

    private Path resolveConfiguredProfilePath() {
        String profile = RightHandAppConfig.getProfile();
        if (StrUtil.isBlank(profile)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.10"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.media_task_archive_service.2"));
        }
        return Path.of(profile).toAbsolutePath().normalize();
    }

    private Path resolveTargetDirectory() {
        return resolveProfileDirectory().resolve(ASSET_DIRECTORY).normalize();
    }

    private MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private ServiceException invalidArchive(String reason) {
        log.error(Messages.get("log.application_core.upgrade.service.impl.official_assets_service_impl.11", reason));
        return new ServiceException(
                Messages.get("error.application_core.upgrade.service.impl.official_assets_service_impl.9"));
    }

    private void deleteRecursivelyQuietly(Path directory) {
        if (Objects.isNull(directory) || !Files.exists(directory)) {
            return;
        }
        try {
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exception) throws IOException {
                    if (Objects.nonNull(exception)) {
                        throw exception;
                    }
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            log.warn(Messages.get(
                    "log.application_core.upgrade.service.impl.official_assets_service_impl.12", directory));
        }
    }

    private record ExtractionStats(long fileCount, long totalBytes) {}

    private record DirectoryStats(long fileCount, long totalBytes) {}
}
