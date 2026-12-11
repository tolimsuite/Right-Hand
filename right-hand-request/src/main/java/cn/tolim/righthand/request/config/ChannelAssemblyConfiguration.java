package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.plugin.llm.SecretResolver;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import cn.tolim.righthand.request.channel.ChannelSecretResolver;
import cn.tolim.righthand.request.channel.HolderChannelGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.util.Base64;

@Configuration(proxyBeanMethods = false)
public class ChannelAssemblyConfiguration {

    @Bean
    public SecretResolver channelSecretResolver(
            @Value("${right-hand.channel.secret-key:}") String secretKey) {
        return new ChannelSecretResolver(cipher(secretKey));
    }

    @Bean
    public ChannelGatewayHolder channelGatewayHolder(
            ChannelSettingsRepository settingsRepository,
            SecretResolver secretResolver,
            @Value("${right-hand.channel.work-dir:./data/channels}") String workDirectory) {
        return new ChannelGatewayHolder(settingsRepository, secretResolver, Path.of(workDirectory));
    }

    @Bean
    public ChannelGateway channelGateway(ChannelGatewayHolder channelGatewayHolder) {
        return new HolderChannelGateway(channelGatewayHolder);
    }

    private static AesGcmCipher cipher(String secretKey) {
        if (secretKey == null || secretKey.isBlank()) {
            return null;
        }
        return new AesGcmCipher(decode(secretKey));
    }

    private static byte[] decode(String secretKey) {
        try {
            return Base64.getDecoder().decode(secretKey);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "channelSecretKey");
        }
    }
}
