package com.righthand.identity.configuration;

import com.righthand.identity.security.OidcClientRegistrationRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({IdentityProperties.class, BrowserLoginProperties.class})
public class IdentityConfiguration {
    @Bean
    public ClientRegistrationRepository brainIdClientRegistrationRepository(
            IdentityProperties identityProperties, BrowserLoginProperties browserProperties) {
        return new OidcClientRegistrationRepository(identityProperties, browserProperties);
    }

    @Bean
    public OAuth2AuthorizationRequestResolver brainIdAuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrationRepository) {
        DefaultOAuth2AuthorizationRequestResolver resolver = new DefaultOAuth2AuthorizationRequestResolver(
                clientRegistrationRepository, "/oauth2/authorization");
        resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
        return resolver;
    }
}
