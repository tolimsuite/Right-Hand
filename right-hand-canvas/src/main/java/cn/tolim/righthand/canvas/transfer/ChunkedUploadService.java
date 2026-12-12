package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class ChunkedUploadService {

    private static final String META_FILE = "meta.json";
    private static final String CHUNK_FILE_PREFIX = "chunk-";
    private static final String ASSEMBLED_PREFIX = ".assembled-";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final String SHA256 = "SHA-256";

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final ObjectMapper objectMapper;
    private final Path tempDirectory;
    private final long chunkSizeLimit;
    private final Duration sessionTtl;
    private final long maxTotalSize;
    private final Clock clock;

    public ChunkedUploadService(AssetRepository assetRepository, ObjectStorage objectStorage,
                                ObjectMapper objectMapper, Path tempDirectory, long chunkSizeLimit,
                                Duration sessionTtl, long maxTotalSize, Clock clock) {
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.tempDirectory = Validate.notNull(tempDirectory, "tempDirectory").toAbsolutePath().normalize();
        this.maxTotalSize = Validate.range(maxTotalSize, "maxTotalSize", 1, Long.MAX_VALUE);
        this.chunkSizeLimit = Validate.range(chunkSizeLimit, "chunkSizeLimit", 1, maxTotalSize);
        Validate.notNull(sessionTtl, "sessionTtl");
        Validate.isTrue(!sessionTtl.isZero() && !sessionTtl.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "sessionTtl");
        this.sessionTtl = sessionTtl;
        this.clock = Validate.notNull(clock, "clock");
    }

    public UploadSession init(String mediaType, long totalSize) {
        Validate.notBlank(mediaType, "mediaType");
        if (totalSize < 1) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "totalSize");
        }
        if (totalSize > maxTotalSize) {
            throw new BizException(CanvasErrorCode.UPLOAD_TOO_LARGE, totalSize);
        }
        Id uploadId = Id.generate();
        writeMeta(sessionDirectory(uploadId.value()),
                new UploadSessionMeta(mediaType, totalSize, clock.instant().toString(), List.of()));
        return new UploadSession(uploadId, chunkSizeLimit);
    }

    public void putChunk(String uploadId, int index, byte[] content) {
        Path directory = requireSession(uploadId);
        UploadSessionMeta meta = readMeta(directory);
        int requiredChunks = chunkCount(meta.totalSize());
        if (index < 0 || index >= requiredChunks) {
            throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, index);
        }
        if (content.length == 0) {
            throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, index);
        }
        if (content.length > chunkSizeLimit) {
            throw new BizException(CanvasErrorCode.UPLOAD_TOO_LARGE, index);
        }
        if (content.length != expectedChunkLength(meta.totalSize(), index, requiredChunks)) {
            throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, index);
        }
        writeChunk(directory, index, content);
        if (meta.chunk(index).isEmpty()) {
            writeMeta(directory, meta.withChunk(new ChunkMeta(index, content.length)));
        }
    }

    public UploadStatus status(String uploadId) {
        Path directory = requireSession(uploadId);
        UploadSessionMeta meta = readMeta(directory);
        int requiredChunks = chunkCount(meta.totalSize());
        return new UploadStatus(new Id(uploadId), meta.mediaType(), meta.totalSize(),
                chunkSizeLimit, receivedChunks(directory, requiredChunks), requiredChunks);
    }

    public MediaAsset complete(String uploadId) {
        Path directory = requireSession(uploadId);
        UploadSessionMeta meta = readMeta(directory);
        int requiredChunks = chunkCount(meta.totalSize());
        List<Integer> missing = IntStream.range(0, requiredChunks)
                .filter(index -> !Files.isRegularFile(directory.resolve(chunkFileName(index))))
                .boxed()
                .toList();
        if (!missing.isEmpty()) {
            throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, missing);
        }
        Path assembled = assemble(directory, requiredChunks);
        try {
            long size = Files.size(assembled);
            if (size != meta.totalSize()) {
                throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, size);
            }
            byte[] content = Files.readAllBytes(assembled);
            String uri = objectStorage.put(content, meta.mediaType());
            MediaAsset asset = new MediaAsset(Id.generate(), null, null, uri, meta.mediaType(), size,
                    null, null, null, sha256(content), clock.instant());
            assetRepository.save(asset);
            deleteSession(directory);
            return asset;
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    public void cancel(String uploadId) {
        deleteSession(requireSession(uploadId));
    }

    public int cleanupExpired(Instant now) {
        Validate.notNull(now, "now");
        if (!Files.isDirectory(tempDirectory)) {
            return 0;
        }
        int removed = 0;
        try (Stream<Path> sessions = Files.list(tempDirectory)) {
            for (Path directory : sessions.toList()) {
                if (!Files.isDirectory(directory)) {
                    continue;
                }
                if (expiredOrUnusable(directory, now)) {
                    deleteSession(directory);
                    removed++;
                }
            }
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
        return removed;
    }

    private boolean expiredOrUnusable(Path directory, Instant now) {
        return readMetaIfUsable(directory)
                .map(meta -> Instant.parse(meta.createdAt()).plus(sessionTtl).isBefore(now))
                .orElse(true);
    }

    private Optional<UploadSessionMeta> readMetaIfUsable(Path directory) {
        Path meta = directory.resolve(META_FILE);
        if (!Files.isRegularFile(meta)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(meta.toFile(), UploadSessionMeta.class));
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }

    private Path assemble(Path directory, int requiredChunks) {
        try {
            Path assembled = Files.createTempFile(directory, ASSEMBLED_PREFIX, TEMP_SUFFIX);
            MessageDigest digest = MessageDigest.getInstance(SHA256);
            try (OutputStream sink = Files.newOutputStream(assembled);
                 DigestOutputStream output = new DigestOutputStream(sink, digest)) {
                for (int index = 0; index < requiredChunks; index++) {
                    try (InputStream chunk = Files.newInputStream(directory.resolve(chunkFileName(index)))) {
                        chunk.transferTo(output);
                    }
                }
            }
            return assembled;
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(SHA256).digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static void writeChunk(Path directory, int index, byte[] content) {
        try {
            Files.write(directory.resolve(chunkFileName(index)), content);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private void writeMeta(Path directory, UploadSessionMeta meta) {
        Path target = directory.resolve(META_FILE);
        Path staged = directory.resolve(META_FILE + TEMP_SUFFIX);
        try {
            Files.createDirectories(directory);
            objectMapper.writeValue(staged.toFile(), meta);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private UploadSessionMeta readMeta(Path directory) {
        try {
            return objectMapper.readValue(directory.resolve(META_FILE).toFile(), UploadSessionMeta.class);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private Path requireSession(String uploadId) {
        Path directory = sessionDirectory(uploadId);
        if (!Files.isDirectory(directory)) {
            throw new BizException(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, uploadId);
        }
        return directory;
    }

    private Path sessionDirectory(String uploadId) {
        return tempDirectory.resolve(canonicalUploadId(uploadId));
    }

    private static String canonicalUploadId(String uploadId) {
        UUID parsed;
        try {
            parsed = UUID.fromString(uploadId);
        } catch (IllegalArgumentException invalid) {
            throw new BizException(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, uploadId);
        }
        if (!parsed.toString().equalsIgnoreCase(uploadId)) {
            throw new BizException(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, uploadId);
        }
        return parsed.toString();
    }

    private int chunkCount(long totalSize) {
        return (int) Math.ceilDiv(totalSize, chunkSizeLimit);
    }

    private long expectedChunkLength(long totalSize, int index, int requiredChunks) {
        return index < requiredChunks - 1
                ? chunkSizeLimit
                : totalSize - chunkSizeLimit * (requiredChunks - 1);
    }

    private static int receivedChunks(Path directory, int requiredChunks) {
        return (int) IntStream.range(0, requiredChunks)
                .filter(index -> Files.isRegularFile(directory.resolve(chunkFileName(index))))
                .count();
    }

    private static String chunkFileName(int index) {
        return CHUNK_FILE_PREFIX + index;
    }

    private static void deleteSession(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    public record UploadSession(Id uploadId, long chunkSizeLimit) {
    }

    public record UploadStatus(Id uploadId, String mediaType, long totalSize, long chunkSizeLimit,
                               int receivedChunks, int requiredChunks) {
    }

    record UploadSessionMeta(String mediaType, long totalSize, String createdAt, List<ChunkMeta> chunks) {

        UploadSessionMeta {
            Validate.notBlank(mediaType, "mediaType");
            chunks = List.copyOf(chunks);
        }

        Optional<ChunkMeta> chunk(int index) {
            return chunks.stream().filter(chunk -> chunk.index() == index).findFirst();
        }

        UploadSessionMeta withChunk(ChunkMeta chunk) {
            List<ChunkMeta> updated = new ArrayList<>(chunks);
            updated.add(chunk);
            updated.sort(Comparator.comparingInt(ChunkMeta::index));
            return new UploadSessionMeta(mediaType, totalSize, createdAt, updated);
        }
    }

    record ChunkMeta(int index, int length) {
    }
}
