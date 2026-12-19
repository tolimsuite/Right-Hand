package cn.tolim.righthand.application.core.assistant.creative.source;

import java.io.IOException;
import java.io.Reader;

public interface CreativeSourceProvider {
    String sourceKind();

    AuthorizedSource authorize(Long userId, String sourceObjectId, String requestedRevision);

    @FunctionalInterface
    interface ReaderFactory {
        Reader open() throws IOException;
    }

    record AuthorizedSource(
            String sourceObjectId,
            String sourceRevision,
            String accessScopeDigest,
            String locatorJson,
            ReaderFactory readerFactory) {}
}
