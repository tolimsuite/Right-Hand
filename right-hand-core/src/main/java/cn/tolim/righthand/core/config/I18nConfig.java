package cn.tolim.righthand.core.config;

import cn.tolim.righthand.communal.i18n.RightHandLocaleContextFilter;
import cn.tolim.righthand.communal.i18n.RightHandLocaleResolver;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.LocaleResolver;

@Configuration
public class I18nConfig {
    @Bean
    public LocaleResolver localeResolver() {
        return new RightHandLocaleResolver();
    }

    @Bean
    public FilterRegistrationBean<RightHandLocaleContextFilter> localeContextFilter(LocaleResolver localeResolver) {
        FilterRegistrationBean<RightHandLocaleContextFilter> registration =
                new FilterRegistrationBean<>(new RightHandLocaleContextFilter(localeResolver));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
