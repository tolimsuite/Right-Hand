package cn.tolim.righthand.plugin.support;

import cn.tolim.righthand.domain.asset.ObjectStorage;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MemoryStorage implements ObjectStorage {

    private final Map<String, byte[]> contents = new HashMap<>();

    public String store(byte[] content) {
        String uri = "memory://assets/" + UUID.randomUUID();
        contents.put(uri, content);
        return uri;
    }

    public byte[] bytes(String uri) {
        return contents.get(uri);
    }

    @Override
    public String put(byte[] content, String mediaType) {
        return store(content);
    }

    @Override
    public Optional<byte[]> get(String uri) {
        return Optional.ofNullable(contents.get(uri));
    }

    @Override
    public Optional<byte[]> getRange(String uri, long offset, int length) {
        byte[] content = contents.get(uri);
        if (content == null || offset >= content.length) {
            return Optional.empty();
        }
        int end = (int) Math.min(content.length, offset + length);
        return Optional.of(Arrays.copyOfRange(content, (int) offset, end));
    }

    @Override
    public boolean delete(String uri) {
        return contents.remove(uri) != null;
    }

    @Override
    public Optional<String> presign(String uri, Duration ttl) {
        return Optional.empty();
    }
}
