package cn.tolim.righthand.communal.integration.crypto.core;

public final class CryptoKeyHolder {

    private static final ThreadLocal<byte[]> AES_KEY = new ThreadLocal<>();

    private CryptoKeyHolder() {}

    public static void setAesKey(byte[] aesKey) {
        AES_KEY.set(aesKey);
    }

    public static byte[] getAesKey() {
        return AES_KEY.get();
    }

    public static boolean hasAesKey() {
        return AES_KEY.get() != null;
    }

    public static void clear() {
        AES_KEY.remove();
    }
}
