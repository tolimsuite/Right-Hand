package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.web.AccountStatusFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class AccountSecurityConfiguration {

    @Bean
    public FilterRegistrationBean<AccountStatusFilter> accountStatusFilter(
            UserRepository userRepository,
            ObjectMapper objectMapper,
            @Value("${right-hand.security.account-status-cache:30s}") Duration cacheTtl) {
        FilterRegistrationBean<AccountStatusFilter> registration = new FilterRegistrationBean<>(
                new AccountStatusFilter(userRepository, objectMapper, Clock.systemUTC(), cacheTtl));
        // Keeps a disabled account out even when the Redis session store cannot be reached.
        registration.addUrlPatterns(ApiPaths.PREFIX + "/*");
        registration.setOrder(Ordered.LOWEST_PRECEDENCE);
        return registration;
    }
}
