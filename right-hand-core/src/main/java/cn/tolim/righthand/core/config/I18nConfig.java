package cn.tolim.righthand.core.config;

import cn.tolim.righthand.communal.constant.Constants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

@Configuration
public class I18nConfig {
    @Bean
    public LocaleResolver localeResolver() {
        return new FixedLocaleResolver(Constants.DEFAULT_LOCALE);
    }
}
