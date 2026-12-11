package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalFileObjectStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void storesAndReadsBackContent() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);
        byte[] content = "pixels 像素".getBytes(StandardCharsets.UTF_8);

        String uri = storage.put(content, "image/png");

        assertTrue(uri.startsWith("file:"));
        assertArrayEquals(content, storage.get(uri).orElseThrow());
    }

    @Test
    void assignsUniqueUriPerPut() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);
        String first = storage.put(new byte[]{1}, "image/png");
        String second = storage.put(new byte[]{1}, "image/png");

        assertNotEquals(first, second);
        assertArrayEquals(new byte[]{1}, storage.get(first).orElseThrow());
        assertArrayEquals(new byte[]{1}, storage.get(second).orElseThrow());
    }

    @Test
    void createsRootDirectoryOnConstruction() {
        Path nested = tempDir.resolve("store/objects");
        new LocalFileObjectStorage(nested);

        assertTrue(Files.isDirectory(nested));
    }

    @Test
    void returnsEmptyForMissingFile() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(Optional.empty(), storage.get(tempDir.resolve("missing.bin").toUri().toString()));
    }

    @Test
    void rejectsUriOutsideRoot() throws IOException {
        Path root = tempDir.resolve("store");
        LocalFileObjectStorage storage = new LocalFileObjectStorage(root);
        Path outside = tempDir.resolve("outside.bin");
        Files.writeString(outside, "secret");

        BizException direct = assertThrows(BizException.class,
                () -> storage.get(outside.toUri().toString()));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, direct.errorCode());
        BizException traversal = assertThrows(BizException.class,
                () -> storage.get(root.resolve("../outside.bin").toUri().toString()));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, traversal.errorCode());
    }

    @Test
    void rejectsNonFileScheme() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("https://example.com/a.bin")).errorCode());
    }

    @Test
    void rejectsMalformedUri() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("not a valid uri")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("file:relative.bin")).errorCode());
    }

    @Test
    void rejectsBlankUri() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get(" ")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get(null)).errorCode());
    }

    @Test
    void rejectsDirectoryUri() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get(tempDir.toUri().toString())).errorCode());
    }

    @Test
    void rejectsPutWithoutContentOrMediaType() {
        LocalFileObjectStorage storage = new LocalFileObjectStorage(tempDir);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.put(null, "image/png")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.put(new byte[]{1}, " ")).errorCode());
    }

    @Test
    void rejectsNullRootDirectory() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new LocalFileObjectStorage(null)).errorCode());
    }
}
