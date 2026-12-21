package cn.tolim.righthand.application.core.tokendance.provider.audio;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceHttpResponse;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class TokenDanceAudioRecoveryStore {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    private static final byte[] MAGIC = "RIGHT_HANDTDAR1".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_AUDIO_BYTES = 96 * 1024 * 1024;
    private static final int MAX_METADATA_BYTES = 256 * 1024;
    private static final long MAX_DIRECTORY_BYTES = 2L * 1024L * 1024L * 1024L;
    private static final long LOCK_WAIT_SECONDS = 5L;
    private static final long RETENTION_DAYS = 7L;
    private static final long COMPLETED_MARKER_HOURS = 1L;
    private static final String SUB_PATH = "media-audio-recovery/tokendance";
    private static final String MARKER_PREFIX = "media:tokendance:audio-recovery:";
    private static final String LOCK_SUFFIX = ":lock";
    private static final Set<String> FORMATS = Set.of("mp3", "wav", "pcm", "pcm16", "flac", "ogg_opus");
    private static final TypeReference<Map<String, Object>> USAGE_TYPE = new TypeReference<>() {};

    private final RedissonClient redissonClient;
    private final String instanceId = UUID.randomUUID().toString();

    public TokenDanceAudioRecoveryStore(RedissonClient redissonClient) {
        this.redissonClient = Objects.requireNonNull(redissonClient, "redissonClient");
    }

    public record GeneratedAudio(
            byte[] bytes,
            String format,
            Long durationMs,
            Map<String, Object> usage,
            String rawResponse,
            String directText) {
        public GeneratedAudio {
            usage = usage == null ? Map.of() : Map.copyOf(usage);
        }
    }

    public record GenerationResult(GeneratedAudio audio, ProviderSubmitResult definitiveFailure) {
        public static GenerationResult success(GeneratedAudio audio) {
            return new GenerationResult(Objects.requireNonNull(audio, "audio"), null);
        }

        public static GenerationResult failure(ProviderSubmitResult failure) {
            return new GenerationResult(null, Objects.requireNonNull(failure, "failure"));
        }
    }

    @FunctionalInterface
    public interface Generator {
        GenerationResult generate() throws Exception;
    }

    static boolean isDefinitiveHttpRejection(TokenDanceHttpResponse response) {
        if (response == null) return false;
        return Set.of(400, 401, 403, 404, 422, 429).contains(response.getStatusCode());
    }

    public ProviderSubmitResult recoverOrGenerate(
            AiModelConfigVo config, MediaAudioGenerateRequest request, byte[] trustedSample, Generator generator) {
        String key = recoveryKey(config, request, trustedSample);
        RLock lock = redissonClient.getLock(MARKER_PREFIX + key + LOCK_SUFFIX);
        boolean locked = false;
        try {
            locked = lock.tryLock(LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
            if (!locked) {
                throw pending(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.3"));
            }
            Path directory = prepareDirectory();
            RBucket<String> markerBucket = redissonClient.getBucket(MARKER_PREFIX + key);
            Marker marker = readMarker(markerBucket.get());
            ProviderSubmitResult recovered = recoverExisting(key, directory, marker, markerBucket);
            if (recovered != null) {
                return recovered;
            }
            writeMarker(markerBucket, Marker.submitting(instanceId));
            GenerationResult generated;
            try {
                generated = generator.generate();
            } catch (Exception exception) {
                writeMarker(markerBucket, Marker.uncertain(instanceId));
                throw exception;
            }
            if (generated == null) {
                writeMarker(markerBucket, Marker.uncertain(instanceId));
                throw pending(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.4"));
            }
            if (generated.definitiveFailure() != null) {
                markerBucket.delete();
                return generated.definitiveFailure();
            }
            GeneratedAudio audio;
            try {
                audio = validate(generated.audio());
            } catch (Exception exception) {
                clear(generated.audio());
                throw exception;
            }
            Path artifact = artifactPath(directory, key);
            try {
                writeArtifactAtomically(artifact, audio);
                writeMarker(markerBucket, Marker.staged(instanceId));
            } catch (Exception exception) {
                clear(audio);
                try {
                    writeMarker(markerBucket, Marker.uncertain(instanceId));
                } catch (Exception ignored) {
                }
                throw pending(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.5"));
            }
            return uploadStaged(artifact, audio, markerBucket);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw pending(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.6"));
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw pending(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_provider_client.3"));
        } finally {
            if (locked) {
                try {
                    if (lock.isHeldByCurrentThread()) {
                        lock.unlock();
                    }
                } catch (Exception exception) {
                    log.warn(Messages.get(
                            "log.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.1",
                            key.substring(0, 12),
                            exception.getClass().getSimpleName()));
                }
            }
        }
    }

    private ProviderSubmitResult recoverExisting(
            String key, Path directory, Marker marker, RBucket<String> markerBucket) throws IOException {
        Path artifact = artifactPath(directory, key);
        if (marker != null && "COMPLETED".equals(marker.state)) {
            return marker.toSubmitResult();
        }
        if (Files.isRegularFile(artifact)) {
            GeneratedAudio audio = readArtifact(artifact);
            try {
                writeMarker(
                        markerBucket,
                        Marker.staged(marker == null ? instanceId : StrUtil.blankToDefault(marker.owner, instanceId)));
            } catch (Exception exception) {
                clear(audio);
                throw exception;
            }
            return uploadStaged(artifact, audio, markerBucket);
        }
        if (marker == null) {
            return null;
        }
        if ("STAGED".equals(marker.state)) {
            throw pending(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.7"));
        }
        throw pending(
                Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.8"));
    }

    private ProviderSubmitResult uploadStaged(Path artifact, GeneratedAudio audio, RBucket<String> markerBucket) {
        try {
            String url = OssFactory.instance()
                    .uploadSuffix(audio.bytes(), suffix(audio.format()), contentType(audio.format()))
                    .getUrl();
            if (StrUtil.isBlank(url)) {
                throw new IOException("empty upload url");
            }
            ProviderSubmitResult result = toSubmitResult(audio, url);
            writeMarker(markerBucket, Marker.completed(instanceId, result));
            Files.deleteIfExists(artifact);
            return result;
        } catch (Exception exception) {
            throw pending(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.9"));
        } finally {
            Arrays.fill(audio.bytes(), (byte) 0);
        }
    }

    private ProviderSubmitResult toSubmitResult(GeneratedAudio audio, String url) {
        return ProviderSubmitResult.builder()
                .ossUrl(url)
                .audioDurationMs(audio.durationMs())
                .usage(audio.usage())
                .rawResponse(audio.rawResponse())
                .directText(audio.directText())
                .build();
    }

    private GeneratedAudio validate(GeneratedAudio audio) {
        if (audio == null
                || audio.bytes() == null
                || audio.bytes().length == 0
                || audio.bytes().length > MAX_AUDIO_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.11"));
        }
        String format = normalizeFormat(audio.format());
        String raw = StrUtil.subWithLength(audio.rawResponse(), 0, MAX_METADATA_BYTES / 2);
        String text = StrUtil.subWithLength(audio.directText(), 0, 16_384);
        return new GeneratedAudio(audio.bytes(), format, audio.durationMs(), audio.usage(), raw, text);
    }

    private String recoveryKey(AiModelConfigVo config, MediaAudioGenerateRequest request, byte[] trustedSample) {
        if (config == null
                || request == null
                || request.getUserId() == null
                || request.getUserId() == 0L
                || config.getProviderId() == null
                || config.getProviderId() <= 0L
                || config.getCredentialVersion() == null
                || config.getCredentialVersion() <= 0
                || StrUtil.isBlank(config.getProtocol())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.1"));
        }
        try {
            ObjectNode root = MAPPER.createObjectNode();
            root.put("ownerId", request.getUserId());
            root.put("providerId", config.getProviderId());
            root.put("credentialVersion", config.getCredentialVersion());
            root.put("protocol", config.getProtocol().trim());
            root.put("realModelCode", StrUtil.blankToDefault(config.getRealModelCode(), config.getModelCode()));
            JsonNode requestNode = MAPPER.valueToTree(request);
            if (requestNode instanceof ObjectNode requestObject
                    && requestObject.path("options") instanceof ObjectNode options) {
                options.remove("referenceSampleUrl");
            }
            root.set("request", requestNode);
            root.put("trustedSampleSha256", trustedSample == null ? "" : sha256(trustedSample));
            return sha256(MAPPER.writeValueAsBytes(root));
        } catch (Exception exception) {
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.2"));
        }
    }

    private Path prepareDirectory() throws IOException {
        String configuredProfile = RightHandAppConfig.getProfile();
        if (StrUtil.isBlank(configuredProfile)) {
            throw new IOException("profile missing");
        }
        Path profile = Paths.get(configuredProfile).toAbsolutePath().normalize();
        Path profileName = profile.getFileName();
        if (profileName == null) {
            throw new IOException("profile invalid");
        }
        Path privateRoot =
                Path.of(RightHandAppConfig.getPrivateProfile()).toAbsolutePath().normalize();
        Path directory = privateRoot.resolve(SUB_PATH).normalize();
        if (!directory.startsWith(privateRoot)) {
            throw new IOException("recovery directory invalid");
        }
        Files.createDirectories(directory);
        restrictDirectory(directory);
        cleanupExpired(directory);
        long size;
        try (var paths = Files.list(directory)) {
            size = paths.filter(path -> path.getFileName().toString().endsWith(".recovery"))
                    .filter(Files::isRegularFile)
                    .mapToLong(path -> {
                        try {
                            return Files.size(path);
                        } catch (IOException ignored) {
                            return 0L;
                        }
                    })
                    .sum();
        }
        if (size > MAX_DIRECTORY_BYTES) {
            throw new IOException("recovery directory full");
        }
        return directory;
    }

    private void cleanupExpired(Path directory) throws IOException {
        Instant cutoff = Instant.now().minus(Duration.ofDays(RETENTION_DAYS));
        try (var paths = Files.list(directory)) {
            for (Path path : paths.toList()) {
                String name = path.getFileName().toString();
                if ((!name.endsWith(".recovery") && !name.endsWith(".tmp")) || !Files.isRegularFile(path)) {
                    continue;
                }
                try {
                    if (Files.getLastModifiedTime(path).toInstant().isBefore(cutoff)) {
                        Files.deleteIfExists(path);
                    }
                } catch (IOException exception) {
                    log.warn(Messages.get(
                            "log.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.2",
                            name,
                            exception.getClass().getSimpleName()));
                }
            }
        }
    }

    private Path artifactPath(Path directory, String key) throws IOException {
        if (key == null || !key.matches("[0-9a-f]{64}")) {
            throw new IOException("recovery key invalid");
        }
        Path artifact = directory.resolve(key + ".recovery").normalize();
        if (!artifact.startsWith(directory)) {
            throw new IOException("recovery path invalid");
        }
        return artifact;
    }

    private void writeArtifactAtomically(Path artifact, GeneratedAudio audio) throws IOException {
        ObjectNode metadata = MAPPER.createObjectNode();
        metadata.put("createdAt", Instant.now().toString());
        metadata.put("format", audio.format());
        if (audio.durationMs() == null) metadata.putNull("durationMs");
        else metadata.put("durationMs", audio.durationMs());
        metadata.set("usage", MAPPER.valueToTree(audio.usage()));
        if (audio.rawResponse() == null) metadata.putNull("rawResponse");
        else metadata.put("rawResponse", audio.rawResponse());
        if (audio.directText() == null) metadata.putNull("directText");
        else metadata.put("directText", audio.directText());
        metadata.put("audioSha256", sha256(audio.bytes()));
        byte[] header = MAPPER.writeValueAsBytes(metadata);
        if (header.length > MAX_METADATA_BYTES) {
            throw new IOException("recovery metadata too large");
        }
        Path temporary = artifact.resolveSibling(artifact.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(temporary, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)))) {
                output.write(MAGIC);
                output.writeInt(header.length);
                output.write(header);
                output.writeInt(audio.bytes().length);
                output.write(audio.bytes());
            }
            restrictFile(temporary);
            try {
                Files.move(temporary, artifact, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, artifact, StandardCopyOption.REPLACE_EXISTING);
            }
            restrictFile(artifact);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private GeneratedAudio readArtifact(Path artifact) throws IOException {
        long size = Files.size(artifact);
        if (size <= MAGIC.length + 8L || size > MAX_AUDIO_BYTES + MAX_METADATA_BYTES + 16L) {
            throw new IOException("recovery artifact size invalid");
        }
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(artifact)))) {
            byte[] magic = input.readNBytes(MAGIC.length);
            if (!MessageDigest.isEqual(MAGIC, magic)) throw new IOException("recovery artifact magic invalid");
            int headerLength = input.readInt();
            if (headerLength <= 0 || headerLength > MAX_METADATA_BYTES)
                throw new IOException("recovery header invalid");
            JsonNode metadata = MAPPER.readTree(input.readNBytes(headerLength));
            int audioLength = input.readInt();
            if (audioLength <= 0 || audioLength > MAX_AUDIO_BYTES) throw new IOException("recovery audio size invalid");
            byte[] audio = input.readNBytes(audioLength);
            if (audio.length != audioLength
                    || input.read() != -1
                    || !MessageDigest.isEqual(
                            sha256(audio).getBytes(StandardCharsets.US_ASCII),
                            metadata.path("audioSha256").asText("").getBytes(StandardCharsets.US_ASCII))) {
                Arrays.fill(audio, (byte) 0);
                throw new IOException("recovery audio checksum invalid");
            }
            Map<String, Object> usage = metadata.path("usage").isObject()
                    ? MAPPER.convertValue(metadata.path("usage"), USAGE_TYPE)
                    : Map.of();
            return new GeneratedAudio(
                    audio,
                    normalizeFormat(metadata.path("format").asText()),
                    metadata.path("durationMs").isIntegralNumber()
                            ? metadata.path("durationMs").longValue()
                            : null,
                    usage,
                    textOrNull(metadata, "rawResponse"),
                    textOrNull(metadata, "directText"));
        }
    }

    private Marker readMarker(String json) {
        if (StrUtil.isBlank(json)) return null;
        try {
            JsonNode node = MAPPER.readTree(json);
            return new Marker(
                    node.path("state").asText(),
                    node.path("owner").asText(null),
                    node.path("ossUrl").asText(null),
                    node.path("durationMs").isIntegralNumber()
                            ? node.path("durationMs").longValue()
                            : null,
                    node.path("usage").isObject() ? MAPPER.convertValue(node.path("usage"), USAGE_TYPE) : Map.of(),
                    node.path("rawResponse").asText(null),
                    node.path("directText").asText(null));
        } catch (Exception exception) {
            return new Marker("UNCERTAIN", null, null, null, Map.of(), null, null);
        }
    }

    private void writeMarker(RBucket<String> bucket, Marker marker) {
        try {
            String json = MAPPER.writeValueAsString(marker.toJson());
            if ("COMPLETED".equals(marker.state)) {
                bucket.set(json, COMPLETED_MARKER_HOURS, TimeUnit.HOURS);
            } else {
                bucket.set(json);
            }
        } catch (Exception exception) {
            throw pending(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.10"));
        }
    }

    private record Marker(
            String state,
            String owner,
            String ossUrl,
            Long durationMs,
            Map<String, Object> usage,
            String rawResponse,
            String directText) {
        static Marker submitting(String owner) {
            return new Marker("SUBMITTING", owner, null, null, Map.of(), null, null);
        }

        static Marker uncertain(String owner) {
            return new Marker("UNCERTAIN", owner, null, null, Map.of(), null, null);
        }

        static Marker staged(String owner) {
            return new Marker("STAGED", owner, null, null, Map.of(), null, null);
        }

        static Marker completed(String owner, ProviderSubmitResult result) {
            return new Marker(
                    "COMPLETED",
                    owner,
                    result.getOssUrl(),
                    result.getAudioDurationMs(),
                    result.getUsage() == null ? Map.of() : result.getUsage(),
                    result.getRawResponse(),
                    result.getDirectText());
        }

        ObjectNode toJson() {
            ObjectNode node = MAPPER.createObjectNode();
            node.put("state", state);
            node.put("owner", owner);
            if (ossUrl != null) node.put("ossUrl", ossUrl);
            if (durationMs != null) node.put("durationMs", durationMs);
            node.set("usage", MAPPER.valueToTree(usage == null ? Map.of() : usage));
            if (rawResponse != null) node.put("rawResponse", rawResponse);
            if (directText != null) node.put("directText", directText);
            return node;
        }

        ProviderSubmitResult toSubmitResult() {
            if (StrUtil.isBlank(ossUrl))
                throw pending(Messages.get(
                        "error.application_core.tokendance.provider.audio.token_dance_audio_recovery_store.11"));
            return ProviderSubmitResult.builder()
                    .ossUrl(ossUrl)
                    .audioDurationMs(durationMs)
                    .usage(usage)
                    .rawResponse(rawResponse)
                    .directText(directText)
                    .build();
        }
    }

    private static String normalizeFormat(String value) {
        String format = StrUtil.blankToDefault(value, "mp3").trim().toLowerCase();
        if (!FORMATS.contains(format))
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.18"));
        return format;
    }

    private static String suffix(String format) {
        return switch (format) {
            case "ogg_opus" -> ".ogg";
            case "pcm16" -> ".pcm";
            default -> "." + format;
        };
    }

    private static String contentType(String format) {
        return switch (format) {
            case "wav" -> "audio/wav";
            case "pcm", "pcm16" -> "audio/pcm";
            case "flac" -> "audio/flac";
            case "ogg_opus" -> "audio/ogg";
            default -> "audio/mpeg";
        };
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String sha256(byte[] input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    private static void clear(GeneratedAudio audio) {
        if (audio != null && audio.bytes() != null) {
            Arrays.fill(audio.bytes(), (byte) 0);
        }
    }

    private static ServiceException pending(String message) {
        return new ServiceException(message);
    }

    private static void restrictDirectory(Path directory) {
        try {
            Files.setPosixFilePermissions(
                    directory,
                    Set.of(
                            PosixFilePermission.OWNER_READ,
                            PosixFilePermission.OWNER_WRITE,
                            PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }

    private static void restrictFile(Path file) {
        try {
            Files.setPosixFilePermissions(
                    file, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }
}
