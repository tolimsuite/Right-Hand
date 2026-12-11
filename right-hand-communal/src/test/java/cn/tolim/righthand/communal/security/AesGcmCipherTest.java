package cn.tolim.righthand.communal.security;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmCipherTest {

    @Test
    void roundTripsPlaintext() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        String plaintext = "canvas 画布 secret";
        assertEquals(plaintext, cipher.decrypt(cipher.encrypt(plaintext)));
        assertEquals("", cipher.decrypt(cipher.encrypt("")));
    }

    @Test
    void usesUniqueNoncePerEncryption() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        String first = cipher.encrypt("same plaintext");
        String second = cipher.encrypt("same plaintext");
        assertNotEquals(first, second);
        assertEquals("same plaintext", cipher.decrypt(first));
        assertEquals("same plaintext", cipher.decrypt(second));
    }

    @Test
    void detectsTamperedCiphertext() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        byte[] payload = Base64.getDecoder().decode(cipher.encrypt("payload"));
        payload[payload.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(payload);

        BizException exception = assertThrows(BizException.class, () -> cipher.decrypt(tampered));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertNotNull(exception.getCause());
    }

    @Test
    void rejectsCiphertextFromDifferentKey() {
        AesGcmCipher encrypting = new AesGcmCipher(randomKey());
        AesGcmCipher decrypting = new AesGcmCipher(randomKey());
        String ciphertext = encrypting.encrypt("payload");

        BizException exception = assertThrows(BizException.class, () -> decrypting.decrypt(ciphertext));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsKeyWithoutExactly32Bytes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AesGcmCipher(null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AesGcmCipher(new byte[16])).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AesGcmCipher(new byte[31])).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AesGcmCipher(new byte[33])).errorCode());
    }

    @Test
    void rejectsMalformedCiphertext() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> cipher.decrypt("not base64 ###")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> cipher.decrypt(Base64.getEncoder().encodeToString(new byte[27]))).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> cipher.decrypt(" ")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> cipher.decrypt(null)).errorCode());
    }

    @Test
    void rejectsNullPlaintext() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> cipher.encrypt(null)).errorCode());
    }

    @Test
    void prefixesCiphertextWithTwelveByteNonce() {
        AesGcmCipher cipher = new AesGcmCipher(randomKey());
        byte[] payload = Base64.getDecoder().decode(cipher.encrypt("abc"));
        assertEquals(12 + "abc".getBytes(StandardCharsets.UTF_8).length + 16, payload.length);
    }

    private static byte[] randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
