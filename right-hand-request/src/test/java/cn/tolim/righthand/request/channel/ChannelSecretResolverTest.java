package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelSecretResolverTest {

    private static byte[] key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }

    @Test
    void returnsNullForAbsentCiphertext() {
        ChannelSecretResolver resolver = new ChannelSecretResolver(new AesGcmCipher(key()));

        assertNull(resolver.resolve(null));
        assertNull(resolver.resolve(" "));
        assertNull(new ChannelSecretResolver(null).resolve(null));
    }

    @Test
    void decryptsCiphertextWithTheConfiguredKey() {
        AesGcmCipher cipher = new AesGcmCipher(key());
        ChannelSecretResolver resolver = new ChannelSecretResolver(cipher);

        assertEquals("sk-test", resolver.resolve(cipher.encrypt("sk-test")));
    }

    @Test
    void failsWhenCiphertextNeedsAMissingKey() {
        ChannelSecretResolver resolver = new ChannelSecretResolver(null);

        BizException exception = assertThrows(BizException.class, () -> resolver.resolve("cipher"));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, exception.errorCode());
        assertEquals(List.of("channelSecretKey"), exception.arguments());
    }

    @Test
    void rejectsCiphertextEncryptedWithAnotherKey() {
        AesGcmCipher otherCipher = new AesGcmCipher(key());
        ChannelSecretResolver resolver = new ChannelSecretResolver(new AesGcmCipher(key()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> resolver.resolve(otherCipher.encrypt("sk-test"))).errorCode());
    }
}
