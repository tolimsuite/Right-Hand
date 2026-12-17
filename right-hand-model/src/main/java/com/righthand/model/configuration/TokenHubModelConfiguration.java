package com.righthand.model.configuration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TokenHubModelProperties.class)
public class TokenHubModelConfiguration {
}
