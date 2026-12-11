package cn.tolim.righthand.domain.asset;

import java.util.Optional;

public interface ObjectStorage {

    String put(byte[] content, String mediaType);

    Optional<byte[]> get(String uri);
}
