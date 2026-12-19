package cn.tolim.righthand.support.crypto;

import java.util.Objects;

public final class CryptoFacade {
    private CryptoFacade() {}

    public record Envelope(boolean encrypted, String iv, boolean gzip, String data) {
        public Envelope {
            Objects.requireNonNull(iv, "iv");
            Objects.requireNonNull(data, "data");
            if (!encrypted) {
                throw new IllegalArgumentException("encrypted must be true");
            }
        }
    }

    public static byte[] generateAesKey() {
        return EnvelopeCryptoUtils.generateAesKey();
    }

    public static Envelope encrypt(byte[] plain, byte[] aesKey, boolean gzip) {
        Objects.requireNonNull(plain, "plain");
        Objects.requireNonNull(aesKey, "aesKey");
        byte[] iv = EnvelopeCryptoUtils.generateIv();
        byte[] payload = gzip ? GzipUtils.compress(plain) : plain;
        byte[] cipher = EnvelopeCryptoUtils.aesGcmEncrypt(payload, aesKey, iv);
        return new Envelope(true, EnvelopeCryptoUtils.base64Encode(iv), gzip, EnvelopeCryptoUtils.base64Encode(cipher));
    }

    public static Envelope encryptUtf8(String plain, byte[] aesKey, boolean gzip) {
        Objects.requireNonNull(plain, "plain");
        return encrypt(EnvelopeCryptoUtils.utf8(plain), aesKey, gzip);
    }

    public static byte[] decrypt(Envelope envelope, byte[] aesKey) {
        Objects.requireNonNull(envelope, "envelope");
        Objects.requireNonNull(aesKey, "aesKey");
        byte[] iv = EnvelopeCryptoUtils.base64Decode(envelope.iv());
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(envelope.data());
        byte[] payload = EnvelopeCryptoUtils.aesGcmDecrypt(cipher, aesKey, iv);
        return envelope.gzip() ? GzipUtils.decompress(payload) : payload;
    }

    public static String decryptUtf8(Envelope envelope, byte[] aesKey) {
        return EnvelopeCryptoUtils.utf8(decrypt(envelope, aesKey));
    }
}
