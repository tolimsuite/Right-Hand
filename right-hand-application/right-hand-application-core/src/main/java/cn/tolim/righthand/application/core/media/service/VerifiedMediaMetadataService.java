package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.core.ManagedStorageResourceReader;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class VerifiedMediaMetadataService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long MAX_BYTES = 512L * 1024 * 1024;
    private static final int DOWNLOAD_ATTEMPTS = 2;
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    private static final int READ_TIMEOUT_MILLIS = 5_000;
    private static final long DOWNLOAD_TIMEOUT_SECONDS = 30;
    private final MediaUrlResolver urls;
    private final MpsConfigManager config;
    private final OssConfigManager ossConfig;
    private final OssTemplate ossTemplate;
    private final ManagedStorageResourceReader managedStorageReader;

    public boolean isConfiguredStorageUrl(String source) {
        if (source == null) return false;
        try {
            OssProperties storage = ossConfig.getOssProperties();
            if (storage == null) return false;
            String base = "local".equalsIgnoreCase(storage.getUploadMode())
                    ? storage.getLocalDomain()
                    : storage.getEffectiveCdnDomain();
            if (base == null || base.isBlank()) return false;
            URI configured = URI.create(base.contains("://") ? base : "https://" + base);
            URI uri = URI.create(source);
            String path = uri.getPath();
            String prefix =
                    configured.getPath() == null ? "" : configured.getPath().replaceAll("/+$", "");
            return uri.getScheme() != null
                    && Set.of("http", "https").contains(uri.getScheme())
                    && uri.getHost() != null
                    && uri.getUserInfo() == null
                    && uri.getFragment() == null
                    && path != null
                    && !path.contains("\\")
                    && java.util.Arrays.stream(path.split("/"))
                            .noneMatch(segment -> ".".equals(segment) || "..".equals(segment))
                    && uri.getScheme().equalsIgnoreCase(configured.getScheme())
                    && uri.getHost().equalsIgnoreCase(configured.getHost())
                    && storagePort(uri) == storagePort(configured)
                    && (prefix.isEmpty() || path.equals(prefix) || path.startsWith(prefix + "/"));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static int storagePort(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    public Metadata inspect(String source, String kind) {
        Path file = null;
        HttpURLConnection connection = null;
        try {
            if (!urls.isSiteImageUrl(source))
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.1"));
            Path managedLocal = managedLocalPath(source);
            if (managedLocal != null) {
                long size = Files.size(managedLocal);
                if (size <= 0 || size > MAX_BYTES)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.verified_media_metadata_service.2"));
                return probe(managedLocal, kind, size);
            }
            String originalAddress = urls.toFullUrl(source);
            URI directCosAddress = signedCosAddress(source, originalAddress);
            long size = 0;
            for (int attempt = 1; attempt <= DOWNLOAD_ATTEMPTS; attempt++) {
                String address =
                        attempt == 1 && directCosAddress != null ? directCosAddress.toString() : originalAddress;
                try {
                    for (int hop = 0; ; hop++) {
                        URI uri = URI.create(address);
                        boolean signedCosHop = directCosAddress != null && uri.equals(directCosAddress);
                        if (!(signedCosHop || urls.isSiteImageUrl(address))
                                || !Set.of("http", "https").contains(uri.getScheme())
                                || uri.getHost() == null
                                || uri.getUserInfo() != null
                                || uri.getFragment() != null) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.service.verified_media_metadata_service.3"));
                        }
                        connection = (HttpURLConnection) uri.toURL().openConnection();
                        connection.setInstanceFollowRedirects(false);
                        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
                        connection.setReadTimeout(READ_TIMEOUT_MILLIS);
                        int status = connection.getResponseCode();
                        if (status >= 300 && status < 400) {
                            String location = connection.getHeaderField("Location");
                            connection.disconnect();
                            connection = null;
                            if (location == null || hop >= 3)
                                throw new ServiceException(Messages.get(
                                        "error.application_core.media.service.verified_media_metadata_service.4"));
                            address = uri.resolve(location).toString();
                            continue;
                        }
                        if (status != 200) {
                            if (signedCosHop && attempt < DOWNLOAD_ATTEMPTS) {
                                throw new java.io.IOException("signed COS read unavailable");
                            }
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.service.verified_media_metadata_service.5"));
                        }
                        break;
                    }
                    if (connection.getContentLengthLong() > MAX_BYTES)
                        throw new ServiceException(
                                Messages.get("error.application_core.media.service.verified_media_metadata_service.6"));
                    file = Files.createTempFile(
                            cn.tolim.righthand.communal.config.RightHandAppConfig.getTemporaryDirectory(),
                            "right-hand-input-metadata-",
                            ".bin");
                    size = 0;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DOWNLOAD_TIMEOUT_SECONDS);
                    try (InputStream input = connection.getInputStream();
                            OutputStream output = Files.newOutputStream(file)) {
                        byte[] buffer = new byte[65536];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            size += count;
                            if (size > MAX_BYTES)
                                throw new ServiceException(Messages.get(
                                        "error.application_core.media.service.verified_media_metadata_service.6"));
                            if (System.nanoTime() > deadline)
                                throw new SocketTimeoutException("media download deadline exceeded");
                            output.write(buffer, 0, count);
                        }
                    }
                    if (size == 0)
                        throw new ServiceException(
                                Messages.get("error.application_core.media.service.verified_media_metadata_service.7"));
                    break;
                } catch (java.io.IOException ex) {
                    if (connection != null) {
                        connection.disconnect();
                        connection = null;
                    }
                    if (file != null) {
                        try {
                            Files.deleteIfExists(file);
                        } catch (Exception cleanupError) {
                            log.warn(Messages.get(
                                    "log.application_core.media.service.verified_media_metadata_service.1", file));
                        }
                        file = null;
                    }
                    if (attempt >= DOWNLOAD_ATTEMPTS) throw ex;
                    log.warn(Messages.get(
                            "log.application_core.media.service.verified_media_metadata_service.2",
                            safeHost(address),
                            kind,
                            attempt,
                            DOWNLOAD_ATTEMPTS));
                }
            }
            return probe(file, kind, size);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.8"));
        } catch (java.io.IOException ex) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_FILE_DOWNLOAD_FAILED,
                    ex instanceof SocketTimeoutException
                            ? Messages.get("error.application_core.media.service.verified_media_metadata_service.21")
                            : Messages.get("error.application_core.media.service.verified_media_metadata_service.22"));
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.media.service.verified_media_metadata_service.3",
                    ex.getClass().getSimpleName()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_input_service.11"));
        } finally {
            if (connection != null) connection.disconnect();
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception ex) {
                    log.warn(
                            Messages.get("log.application_core.media.service.verified_media_metadata_service.4", file));
                }
            }
        }
    }

    public byte[] readTrustedBytes(String source, int maxBytes) {
        if (!urls.isSiteImageUrl(source) || maxBytes <= 0 || maxBytes > 384 * 1024 * 1024)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.9"));
        try {
            Path local = managedLocalPath(source);
            if (local != null) {
                long length = Files.size(local);
                if (length <= 0 || length > maxBytes)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.verified_media_metadata_service.10"));
                return Files.readAllBytes(local);
            }
            var managed = managedStorageReader.read(source, maxBytes, CONNECT_TIMEOUT_MILLIS);
            if (managed.truncated())
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.6"));
            if (managed.bytes().length > 0) return managed.bytes();
            return cn.tolim.righthand.application.core.tokendance.security.TokenDancePublicMediaDownloader.download(
                    urls.toFullUrl(source), CONNECT_TIMEOUT_MILLIS, 180000, maxBytes);
        } catch (java.io.IOException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.11"));
        }
    }

    public boolean hasGeneratedStorageFallback(String source) {
        OssProperties storage = ossConfig.getOssProperties();
        if (storage == null || "local".equalsIgnoreCase(storage.getUploadMode()) || !urls.isSiteImageUrl(source))
            return false;
        try {
            return managedLocalPath(source) != null;
        } catch (java.io.IOException | RuntimeException unavailable) {
            return false;
        }
    }

    private Path managedLocalPath(String source) throws java.io.IOException {
        OssProperties properties = ossConfig.getOssProperties();
        if (properties == null) return null;
        boolean localStorage = "local".equalsIgnoreCase(properties.getUploadMode());
        String relative = urls.toRelativePath(source);
        String prefix = Constants.RESOURCE_PREFIX + "/";
        if (localStorage
                && relative != null
                && relative.startsWith("/")
                && !relative.startsWith(prefix)
                && Objects.equals(source, urls.toFullUrl(Constants.RESOURCE_PREFIX + relative))) {
            relative = Constants.RESOURCE_PREFIX + relative;
        }
        if (!localStorage && (relative == null || !relative.startsWith(prefix + "media/"))) return null;
        if (relative == null
                || !relative.startsWith(prefix)
                || relative.contains("..")
                || relative.contains("\\")
                || RightHandAppConfig.getProfile() == null
                || RightHandAppConfig.getProfile().isBlank()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.3"));
        }
        Path configuredRoot = Path.of(RightHandAppConfig.getProfile());
        if (!localStorage && !Files.isDirectory(configuredRoot)) return null;
        Path root = configuredRoot.toRealPath();
        Path candidate = root.resolve(relative.substring(prefix.length())).normalize();
        if (!localStorage && !Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) return null;
        Path file = candidate.toRealPath();
        if (!file.startsWith(root) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.5"));
        }
        return file;
    }

    public Metadata inspectUpload(org.springframework.web.multipart.MultipartFile upload, String kind) {
        if (upload == null
                || upload.isEmpty()
                || upload.getSize() > MAX_BYTES
                || !Set.of("image", "video", "audio").contains(kind)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.12"));
        }
        Path file = null;
        try {
            file = Files.createTempFile(
                    cn.tolim.righthand.communal.config.RightHandAppConfig.getTemporaryDirectory(),
                    "right-hand-upload-metadata-",
                    ".bin");
            long size = 0;
            try (InputStream input = upload.getInputStream();
                    OutputStream output = Files.newOutputStream(file)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    size += count;
                    if (size > MAX_BYTES)
                        throw new ServiceException(
                                Messages.get("error.application_core.media.service.verified_media_metadata_service.6"));
                    output.write(buffer, 0, count);
                }
            }
            if (size == 0 || size != upload.getSize())
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.13"));
            return probe(file, kind, size);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.8"));
        } catch (ServiceException invalid) {
            throw invalid;
        } catch (Exception invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.14"));
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception cleanup) {
                    log.warn(
                            Messages.get("log.application_core.media.service.verified_media_metadata_service.5", file));
                }
            }
        }
    }

    static Process startProbe(java.util.List<String> command) {
        try {
            return new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (java.io.IOException unavailable) {
            log.warn(Messages.get(
                    "log.application_core.media.service.verified_media_metadata_service.6",
                    unavailable.getClass().getSimpleName()));
            ServiceException rejected = MediaPreparationErrorCode.QUOTE_UNAVAILABLE.reject(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.20"));
            rejected.initCause(unavailable);
            throw rejected;
        }
    }

    private Metadata probe(Path file, String kind, long size) throws Exception {
        return probe(file, kind, size, false);
    }

    private Metadata probe(Path file, String kind, long size, boolean mp3Hint) throws Exception {
        Process process = null;
        try {
            java.util.List<String> command = new java.util.ArrayList<>(java.util.List.of(
                    config.getMpsProperties().getFfprobePath(),
                    "-v",
                    "error",
                    "-protocol_whitelist",
                    "file,pipe",
                    "-select_streams",
                    "audio".equals(kind) ? "a:0" : "v:0"));
            if ("image".equals(kind)) command.add("-count_frames");
            if (mp3Hint) command.addAll(java.util.List.of("-f", "mp3"));
            command.addAll(java.util.List.of(
                    "-show_entries",
                    "stream=codec_name,width,height,avg_frame_rate,duration,nb_read_frames:format=duration,format_name:format_tags=major_brand",
                    "-of",
                    "json",
                    file.toString()));
            process = startProbe(command);
            if (!process.waitFor(8, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.15"));
            byte[] response = process.getInputStream().readNBytes(65537);
            if (response.length > 65536)
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.15"));
            JsonNode root = JSON.readTree(response);
            JsonNode stream = root.path("streams").path(0);
            if (!stream.isObject() && !mp3Hint && "audio".equals(kind) && hasId3Tag(file)) {
                return probe(file, kind, size, true);
            }
            if (!stream.isObject())
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.16"));
            BigDecimal duration = positiveDecimal(stream.path("duration").asText());
            if (duration == null)
                duration = positiveDecimal(root.path("format").path("duration").asText());
            if (!"image".equals(kind) && (duration == null || duration.signum() <= 0))
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.17"));
            BigDecimal fps = null;
            String[] fraction = stream.path("avg_frame_rate").asText().split("/");
            if (fraction.length == 2 && !"0".equals(fraction[1])) {
                fps = new BigDecimal(fraction[0]).divide(new BigDecimal(fraction[1]), 12, RoundingMode.HALF_UP);
            }
            Dimensions dimensions = normalizedImageDimensions(
                    file,
                    kind,
                    stream.path("width").asInt(0),
                    stream.path("height").asInt(0));
            return new Metadata(
                    size,
                    duration,
                    dimensions.width(),
                    dimensions.height(),
                    fps,
                    format(kind, stream.path("codec_name").asText(), root.path("format"), file),
                    stream.path("codec_name").asText(),
                    stream.path("nb_read_frames").asInt(0));
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }

    private static boolean hasId3Tag(Path file) throws java.io.IOException {
        try (InputStream input = Files.newInputStream(file)) {
            return input.read() == 'I' && input.read() == 'D' && input.read() == '3';
        }
    }

    private static Dimensions normalizedImageDimensions(Path file, String kind, int width, int height) {
        if (!"image".equals(kind) || width <= 0 || height <= 0) return new Dimensions(width, height);
        try {
            var metadata = ImageMetadataReader.readMetadata(file.toFile());
            ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (directory == null || !directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return new Dimensions(width, height);
            }
            int orientation = directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            if (orientation > 8)
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.verified_media_metadata_service.18"));
            if (orientation <= 1) return new Dimensions(width, height);
            return orientation >= 5 ? new Dimensions(height, width) : new Dimensions(width, height);
        } catch (ServiceException invalid) {
            throw invalid;
        } catch (Exception unreadable) {
            log.debug(Messages.get(
                    "log.application_core.media.service.verified_media_metadata_service.7",
                    unreadable.getClass().getSimpleName()));
            return new Dimensions(width, height);
        }
    }

    private record Dimensions(int width, int height) {}

    private URI signedCosAddress(String source, String originalAddress) {
        OssProperties properties = ossConfig.getOssProperties();
        if (properties == null
                || !"cos".equalsIgnoreCase(properties.getUploadMode())
                || properties.getCosBucketName() == null
                || properties.getCosRegion() == null) return null;
        String expectedHost = properties.getCosBucketName() + ".cos." + properties.getCosRegion() + ".myqcloud.com";
        try {
            URI original = URI.create(originalAddress);
            URI cdn = URI.create(properties.getEffectiveCdnDomain());
            if (!"https".equalsIgnoreCase(original.getScheme())
                    || !"https".equalsIgnoreCase(cdn.getScheme())
                    || !cdn.getHost().equalsIgnoreCase(original.getHost())
                    || cdn.getPort() != original.getPort()
                    || original.getUserInfo() != null
                    || original.getFragment() != null
                    || original.getRawQuery() != null) return null;
            URI signed = URI.create(ossTemplate.getSignedUrl(source, 120));
            if (!"https".equalsIgnoreCase(signed.getScheme())
                    || !expectedHost.equalsIgnoreCase(signed.getHost())
                    || !signed.getRawPath().equals(original.getRawPath())
                    || signed.getRawQuery() == null
                    || signed.getUserInfo() != null
                    || signed.getFragment() != null
                    || signed.getPort() != -1) return null;
            return signed;
        } catch (RuntimeException ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.verified_media_metadata_service.8",
                    ex.getClass().getSimpleName()));
            return null;
        }
    }

    public String trustedCosObjectPath(String source, String bucket, String region) {
        OssProperties properties = ossConfig.getOssProperties();
        if (properties == null
                || !"cos".equalsIgnoreCase(properties.getUploadMode())
                || !Objects.equals(properties.getCosBucketName(), bucket)
                || !Objects.equals(properties.getCosRegion(), region)) {
            log.error(
                    "COS media mapping config rejected, configured={}, cosMode={}, bucketMatch={}, regionMatch={}",
                    properties != null,
                    properties != null && "cos".equalsIgnoreCase(properties.getUploadMode()),
                    properties != null && Objects.equals(properties.getCosBucketName(), bucket),
                    properties != null && Objects.equals(properties.getCosRegion(), region));
            return null;
        }
        URI signed = signedCosAddress(source, urls.toFullUrl(source));
        if (signed != null) return signed.getPath();
        try {
            URI original = URI.create(urls.toFullUrl(source));
            URI configured = URI.create(properties.getEffectiveCdnDomain());
            String path = original.getRawPath();
            String basePath = configured.getRawPath();
            if (!"https".equalsIgnoreCase(original.getScheme())
                    || !"https".equalsIgnoreCase(configured.getScheme())
                    || !Objects.equals(original.getHost(), configured.getHost())
                    || original.getPort() != configured.getPort()
                    || original.getPort() != -1
                    || original.getUserInfo() != null
                    || original.getRawQuery() != null
                    || original.getFragment() != null
                    || path == null
                    || path.length() > 1024
                    || !path.matches("/[A-Za-z0-9._/-]+")
                    || path.contains("//")
                    || path.equals("/.")
                    || path.startsWith("/./")
                    || path.contains("/../")
                    || path.endsWith("/..")
                    || path.endsWith("/.")
                    || path.contains("/./")
                    || basePath != null
                            && !basePath.isBlank()
                            && !"/".equals(basePath)
                            && !path.startsWith(basePath.endsWith("/") ? basePath : basePath + "/")) {
                log.error(
                        "COS media mapping address rejected, sourceHttps={}, cdnHttps={}, hostMatch={}, portMatch={}, pathSafe={}, queryFree={}",
                        "https".equalsIgnoreCase(original.getScheme()),
                        "https".equalsIgnoreCase(configured.getScheme()),
                        Objects.equals(original.getHost(), configured.getHost()),
                        original.getPort() == configured.getPort(),
                        path != null && path.length() <= 1024 && path.matches("/[A-Za-z0-9._/-]+"),
                        original.getRawQuery() == null);
                return null;
            }
            return path;
        } catch (RuntimeException ex) {
            log.error(
                    "COS media mapping parse rejected, errorType={}",
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private static String safeHost(String address) {
        try {
            return URI.create(address).getHost();
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    private static BigDecimal positiveDecimal(String value) {
        try {
            BigDecimal number = new BigDecimal(value);
            return number.signum() > 0 ? number : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String format(String kind, String codec, JsonNode container, Path file) {
        String format = container.path("format_name").asText().toLowerCase(Locale.ROOT);
        String brand =
                container.path("tags").path("major_brand").asText().trim().toLowerCase(Locale.ROOT);
        if ("image".equals(kind)
                && "hevc".equals(codec)
                && Set.of("heic", "heix", "hevc", "hevx", "mif1", "msf1").contains(brand)) return "heif";
        if ("image".equals(kind)
                && (format.contains("mov")
                        || format.contains("avi")
                        || format.contains("matroska")
                        || format.contains("mpegts")
                        || format.contains("flv"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.16"));
        }
        if ("image".equals(kind))
            return switch (codec) {
                case "mjpeg" -> {
                    if (format.contains("mov") || format.contains("avi"))
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.verified_media_metadata_service.16"));
                    yield "jpeg";
                }
                case "jpeg2000" -> "jp2";
                case "tiff" -> "tiff";
                case "png", "webp", "bmp", "gif", "apng" -> codec;
                default ->
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.verified_media_metadata_service.19"));
            };
        if (format.contains("mov")) return "audio".equals(kind) ? "m4a" : "qt".equals(brand) ? "mov" : "mp4";
        if (format.contains("matroska") || format.contains("webm")) {
            String docType = detectEbmlDocType(file);
            if ("webm".equals(docType)) return "webm";
            if ("matroska".equals(docType)) return "mkv";
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.verified_media_metadata_service.19"));
        }
        if (format.contains("mp3")) return "mp3";
        return format.split(",")[0];
    }

    static String detectEbmlDocType(Path file) {
        if (file == null) return null;
        try (InputStream input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(65_536);
            if (bytes.length < 6
                    || (bytes[0] & 0xff) != 0x1a
                    || (bytes[1] & 0xff) != 0x45
                    || (bytes[2] & 0xff) != 0xdf
                    || (bytes[3] & 0xff) != 0xa3) return null;
            Vint headerSize = readEbmlVint(bytes, 4, true);
            if (headerSize == null || headerSize.unknown()) return null;
            long headerEndValue = 4L + headerSize.length() + headerSize.value();
            if (headerEndValue > bytes.length || headerEndValue > Integer.MAX_VALUE) return null;
            int offset = 4 + headerSize.length();
            int end = (int) headerEndValue;
            while (offset < end) {
                Vint id = readEbmlVint(bytes, offset, false);
                if (id == null) return null;
                offset += id.length();
                Vint size = readEbmlVint(bytes, offset, true);
                if (size == null || size.unknown() || size.value() > end - offset - size.length()) return null;
                offset += size.length();
                int valueLength = (int) size.value();
                if (id.value() == 0x4282L) {
                    if (valueLength <= 0 || valueLength > 32) return null;
                    return new String(bytes, offset, valueLength, StandardCharsets.US_ASCII)
                            .trim()
                            .toLowerCase(Locale.ROOT);
                }
                offset += valueLength;
            }
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Vint readEbmlVint(byte[] bytes, int offset, boolean size) {
        if (bytes == null || offset < 0 || offset >= bytes.length) return null;
        int first = bytes[offset] & 0xff;
        int length = 1;
        int mask = 0x80;
        while (length <= 8 && (first & mask) == 0) {
            length++;
            mask >>>= 1;
        }
        if (length > 8 || offset + length > bytes.length || !size && length > 4) return null;
        long value = size ? first & (mask - 1L) : first;
        for (int index = 1; index < length; index++) value = value << 8 | bytes[offset + index] & 0xffL;
        boolean unknown = size && value == (1L << (7 * length)) - 1L;
        return new Vint(value, length, unknown);
    }

    private record Vint(long value, int length, boolean unknown) {}

    public record Metadata(
            long sizeBytes,
            BigDecimal durationSeconds,
            int width,
            int height,
            BigDecimal fps,
            String format,
            String codec,
            int frameCount) {}
}
