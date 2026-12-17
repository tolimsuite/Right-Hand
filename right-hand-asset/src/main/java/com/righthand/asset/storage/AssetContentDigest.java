package com.righthand.asset.storage;

import com.righthand.support.crypto.Sha256;

final class AssetContentDigest {
    private AssetContentDigest() {
    }

    static String sha256(byte[] content) {
        return Sha256.hex(content);
    }
}
