package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.ObjectStorage;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
        if (!Files.isRegularFile(path)) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        try {
            return Optional.of(Files.readAllBytes(path));
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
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
