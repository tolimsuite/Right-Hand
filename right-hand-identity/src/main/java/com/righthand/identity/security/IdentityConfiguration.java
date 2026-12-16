package com.righthand.identity.security;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({IdentityProperties.class, BrowserLoginProperties.class})
public class IdentityConfiguration {
    @Bean
    public JwtDecoder jwtDecoder(IdentityProperties properties) {
        requireConfigured(properties.getIssuerUri(), "right-hand.identity.issuer-uri");
        requireConfigured(properties.getJwkSetUri(), "right-hand.identity.jwk-set-uri");
        requireConfigured(properties.getAudience(), "right-hand.identity.audience");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.getJwkSetUri()).build();
        var audienceValidator = new JwtClaimValidator<List<String>>(
                "aud",
                audience -> audience != null && audience.contains(properties.getAudience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.getIssuerUri()), audienceValidator));
        return decoder;
    }

    private static void requireConfigured(String value, String property) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(property + " must be configured");
        }
    }
}
