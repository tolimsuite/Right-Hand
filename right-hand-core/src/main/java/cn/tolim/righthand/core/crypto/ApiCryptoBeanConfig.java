package cn.tolim.righthand.core.crypto;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.crypto.config.CryptoPathProperties;
import cn.tolim.righthand.communal.integration.crypto.core.ApiCryptoConfigProvider;
import cn.tolim.righthand.communal.integration.crypto.core.CryptoPolicyResolver;
import cn.tolim.righthand.communal.integration.crypto.core.EnvelopeCryptoTemplate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CryptoPathProperties.class)
public class ApiCryptoBeanConfig {

    @Bean
    public ApiCryptoConfigProvider apiCryptoConfigProvider(ConfigService configService) {
        return new ApiCryptoConfigProvider(configService);
    }

    @Bean
    public EnvelopeCryptoTemplate envelopeCryptoTemplate(ApiCryptoConfigProvider provider) {
        return new EnvelopeCryptoTemplate(provider);
    }

    @Bean
    public CryptoPolicyResolver cryptoPolicyResolver(
            ApiCryptoConfigProvider provider, CryptoPathProperties pathProperties) {
        return new CryptoPolicyResolver(provider, pathProperties);
    }
}
