package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.ObjectStorage;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

public final class LocalFileObjectStorage implements ObjectStorage {

    private static final String FILE_SCHEME = "file";
    private static final String OBJECT_SUFFIX = ".bin";

    private final Path root;

    public LocalFileObjectStorage(Path rootDirectory) {
        this.root = Validate.notNull(rootDirectory, "rootDirectory").toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    @Override
    public String put(byte[] content, String mediaType) {
        Validate.notNull(content, "content");
        Validate.notBlank(mediaType, "mediaType");
        Path target = root.resolve(UUID.randomUUID() + OBJECT_SUFFIX);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(root, ".upload-", ".tmp");
            Files.write(temp, content);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
        return target.toUri().toString();
    }

    @Override
    public Optional<byte[]> get(String uri) {
        Path path = resolveFile(uri);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        requireRegularFile(path);
        try {
            return Optional.of(Files.readAllBytes(path));
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    @Override
    public Optional<byte[]> getRange(String uri, long offset, int length) {
        Validate.range(offset, "offset", 0, Long.MAX_VALUE);
        Validate.range(length, "length", 1, Integer.MAX_VALUE);
        Path path = resolveFile(uri);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        requireRegularFile(path);
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            long size = channel.size();
            if (offset >= size) {
                return Optional.empty();
            }
            ByteBuffer buffer = ByteBuffer.allocate((int) Math.min(length, size - offset));
            channel.position(offset);
            while (buffer.hasRemaining()) {
                if (channel.read(buffer) <= 0) {
                    break;
                }
            }
            return Optional.of(Arrays.copyOf(buffer.array(), buffer.position()));
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    @Override
    public boolean delete(String uri) {
        Path path = resolveFile(uri);
        if (!Files.exists(path)) {
            return false;
        }
        requireRegularFile(path);
        try {
            return Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    @Override
    public Optional<String> presign(String uri, Duration ttl) {
        Validate.notBlank(uri, "uri");
        ValidateTtl.requirePositive(ttl);
        return Optional.empty();
    }

    private static void requireRegularFile(Path path) {
        if (!Files.isRegularFile(path)) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
    }

    private Path resolveFile(String uri) {
        Validate.notBlank(uri, "uri");
        URI parsed;
        try {
            parsed = URI.create(uri);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "uri");
        }
        if (!FILE_SCHEME.equalsIgnoreCase(parsed.getScheme())) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        Path path;
        try {
            path = Path.of(parsed).toAbsolutePath().normalize();
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "uri");
        }
        if (!path.startsWith(root)) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        return path;
    }
}
