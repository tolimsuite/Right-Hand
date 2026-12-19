package cn.tolim.righthand.support.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.support.exception.ApiCryptoException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CryptoFacadeTest {

    @Test
    void aesGcmEnvelopeRoundTripsWithAndWithoutGzip() {
        byte[] key = CryptoFacade.generateAesKey();
        assertEquals(32, key.length);
        String plain = "Right-Hand 信封加密 AES-GCM-256 / 你好，世界".repeat(8);

        CryptoFacade.Envelope plainEnvelope = CryptoFacade.encryptUtf8(plain, key, false);
        assertTrue(plainEnvelope.encrypted());
        assertFalse(plainEnvelope.gzip());
        assertEquals(plain, CryptoFacade.decryptUtf8(plainEnvelope, key));

        CryptoFacade.Envelope gzipEnvelope = CryptoFacade.encryptUtf8(plain, key, true);
        assertTrue(gzipEnvelope.gzip());
        assertEquals(plain, CryptoFacade.decryptUtf8(gzipEnvelope, key));
        assertTrue(gzipEnvelope.data().length() < plainEnvelope.data().length());
        assertNotEquals(plainEnvelope.iv(), gzipEnvelope.iv());
    }

    @Test
    void emptyPayloadAndTamperingAreHandled() {
        byte[] key = CryptoFacade.generateAesKey();
        CryptoFacade.Envelope empty = CryptoFacade.encrypt(new byte[0], key, true);
        assertEquals(0, CryptoFacade.decrypt(empty, key).length);

        CryptoFacade.Envelope envelope = CryptoFacade.encryptUtf8("secret", key, false);
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(envelope.data());
        cipher[cipher.length - 1] ^= 0x01;
        CryptoFacade.Envelope tampered =
                new CryptoFacade.Envelope(true, envelope.iv(), false, EnvelopeCryptoUtils.base64Encode(cipher));
        assertThrows(ApiCryptoException.class, () -> CryptoFacade.decrypt(tampered, key));
        assertThrows(ApiCryptoException.class, () -> CryptoFacade.decrypt(envelope, CryptoFacade.generateAesKey()));
    }

    @Test
    void gzipAndRsaHelpersWork() throws Exception {
        byte[] source = "gzip payload 中文".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(source, GzipUtils.decompress(GzipUtils.compress(source)));
        assertEquals(0, GzipUtils.compress(null).length);
        assertEquals(0, GzipUtils.decompress(null).length);
        assertThrows(ApiCryptoException.class, () -> GzipUtils.decompress(new byte[] {1, 2, 3}));

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        String publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        byte[] aesKey = CryptoFacade.generateAesKey();
        byte[] encrypted = EnvelopeCryptoUtils.rsaEncrypt(aesKey, publicKey);
        assertArrayEquals(aesKey, EnvelopeCryptoUtils.rsaDecrypt(encrypted, privateKey));
    }
}
