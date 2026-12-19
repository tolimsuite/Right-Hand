package cn.tolim.righthand.application.core.assistant.source.service;

public interface AssistantSourceBlobStore {
    String store(byte[] immutableBytes, String safeExtension);

    byte[] read(String serverLocator, long expectedByteCount);

    void deleteQuietly(String serverLocator);
}
