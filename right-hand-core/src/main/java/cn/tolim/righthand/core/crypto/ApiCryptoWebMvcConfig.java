package cn.tolim.righthand.core.crypto;

import cn.tolim.righthand.communal.integration.crypto.core.CryptoPolicyResolver;
import cn.tolim.righthand.communal.integration.crypto.core.EnvelopeCryptoTemplate;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class ApiCryptoWebMvcConfig implements WebMvcConfigurer {

    private final CryptoPolicyResolver policyResolver;
    private final EnvelopeCryptoTemplate cryptoTemplate;

    public ApiCryptoWebMvcConfig(CryptoPolicyResolver policyResolver, EnvelopeCryptoTemplate cryptoTemplate) {
        this.policyResolver = policyResolver;
        this.cryptoTemplate = cryptoTemplate;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new ApiCryptoInterceptor(policyResolver, cryptoTemplate))
                .addPathPatterns("/**")
                .order(-100);
    }
}
