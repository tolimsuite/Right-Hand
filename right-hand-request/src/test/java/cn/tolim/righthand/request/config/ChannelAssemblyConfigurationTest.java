package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.plugin.llm.SecretResolver;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import cn.tolim.righthand.request.channel.RecordingChannelSettingsRepository;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelAssemblyConfigurationTest {

    private final ChannelAssemblyConfiguration configuration = new ChannelAssemblyConfiguration();

    private static byte[] key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }

    @Test
    void buildsAResolverThatDecryptsWithTheConfiguredKey() {
        byte[] key = key();
        SecretResolver resolver = configuration.channelSecretResolver(Base64.getEncoder().encodeToString(key));

        assertEquals("sk-test", resolver.resolve(new AesGcmCipher(key).encrypt("sk-test")));
    }

    @Test
    void buildsAResolverWithoutAKeyWhenThePropertyIsBlank() {
        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, assertThrows(BizException.class,
                () -> configuration.channelSecretResolver("").resolve("cipher")).errorCode());
        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, assertThrows(BizException.class,
                () -> configuration.channelSecretResolver(null).resolve("cipher")).errorCode());
    }

    @Test
    void rejectsAKeyThatIsNotAValidAesKey() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> configuration.channelSecretResolver("not-base64!")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> configuration.channelSecretResolver(Base64.getEncoder().encodeToString(new byte[8])))
                .errorCode());
    }

    @Test
    void createsAHolderThatDoesNotReadSettingsUntilUsed() {
        byte[] key = key();
        RecordingChannelSettingsRepository repository = new RecordingChannelSettingsRepository();
        repository.setSettings(List.of(new ChannelModelSettings(Id.generate(), "openai", "image-1",
                ChannelCapability.IMAGE, "http://localhost:1/v1",
                new AesGcmCipher(key).encrypt("sk-test"))));
        SecretResolver resolver = configuration.channelSecretResolver(
                Base64.getEncoder().encodeToString(key));

        ChannelGatewayHolder holder = configuration.channelGatewayHolder(repository, resolver,
                "build/test-channels");

        assertEquals(0, repository.reads());
        assertFalse(holder.router().supports(ChannelCapability.LLM));
        assertEquals(1, repository.reads());
    }
}
