package cn.tolim.righthand.support.crypto;

import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

public final class EnvelopeCryptoUtils {

    private static final String AES_TRANSFORM = "AES/GCM/NoPadding";

    private static final String RSA_TRANSFORM = "RSA/ECB/OAEPPadding";

    public static final int GCM_IV_LENGTH = 12;

    public static final int GCM_TAG_BIT_LENGTH = 128;

    public static final int AES_KEY_LENGTH = 32;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Base64.Encoder B64_ENCODER = Base64.getEncoder();
    private static final Base64.Decoder B64_DECODER = Base64.getDecoder();

    private EnvelopeCryptoUtils() {}

    public static byte[] generateAesKey() {
        byte[] key = new byte[AES_KEY_LENGTH];
        SECURE_RANDOM.nextBytes(key);
        return key;
    }

    public static byte[] generateIv() {
        byte[] iv = new byte[GCM_IV_LENGTH];
        SECURE_RANDOM.nextBytes(iv);
        return iv;
    }

    public static byte[] aesGcmEncrypt(byte[] plain, byte[] aesKey, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), spec);
            return cipher.doFinal(plain);
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.envelope_crypto_utils.1"), e);
        }
    }

    public static byte[] aesGcmDecrypt(byte[] cipherText, byte[] aesKey, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance(AES_TRANSFORM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), spec);
            return cipher.doFinal(cipherText);
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.envelope_crypto_utils.2"), e);
        }
    }

    public static byte[] rsaEncrypt(byte[] data, String publicKeyB64) {
        try {
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(B64_DECODER.decode(publicKeyB64));
            PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec);
            Cipher cipher = Cipher.getInstance(RSA_TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, buildOaepSpec());
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.envelope_crypto_utils.3"), e);
        }
    }

    public static byte[] rsaDecrypt(byte[] cipherText, String privateKeyB64) {
        try {
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(B64_DECODER.decode(privateKeyB64));
            PrivateKey privateKey = KeyFactory.getInstance("RSA").generatePrivate(keySpec);
            Cipher cipher = Cipher.getInstance(RSA_TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, privateKey, buildOaepSpec());
            return cipher.doFinal(cipherText);
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.envelope_crypto_utils.4"), e);
        }
    }

    private static OAEPParameterSpec buildOaepSpec() {
        return new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
    }

    public static String base64Encode(byte[] data) {
        return B64_ENCODER.encodeToString(data);
    }

    public static byte[] base64Decode(String data) {
        return B64_DECODER.decode(data);
    }

    public static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    public static String utf8(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
