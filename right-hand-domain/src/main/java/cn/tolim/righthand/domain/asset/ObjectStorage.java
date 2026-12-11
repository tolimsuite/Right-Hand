package cn.tolim.righthand.domain.asset;

import java.time.Duration;
import java.util.Optional;

public interface ObjectStorage {

    String put(byte[] content, String mediaType);

    Optional<byte[]> get(String uri);

    Optional<byte[]> getRange(String uri, long offset, int length);

    boolean delete(String uri);

    Optional<String> presign(String uri, Duration ttl);
}
