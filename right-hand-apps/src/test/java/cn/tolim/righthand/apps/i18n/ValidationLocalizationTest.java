package cn.tolim.righthand.apps.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import cn.tolim.righthand.support.i18n.Messages;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ValidationLocalizationTest {
    private static final String KEY = "validation.application_core.agent.dto.agent_info_request.1";

    private LocalValidatorFactoryBean validator;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        messageSource.setUseCodeAsDefaultMessage(true);
        validator = new LocalValidatorFactoryBean();
        validator.setValidationMessageSource(messageSource);
        validator.afterPropertiesSet();
    }

    @AfterEach
    void tearDown() {
        validator.close();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void resolvesBeanValidationMessageByRequestLocale() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        String chinese = validator.validate(new Form("")).iterator().next().getMessage();
        assertEquals("智能体编码不能为空", chinese);

        LocaleContextHolder.setLocale(Locale.ENGLISH);
        String english = validator.validate(new Form("")).iterator().next().getMessage();
        assertEquals(Messages.get(Locale.ENGLISH, KEY), english);
        assertNotEquals(chinese, english);
    }

    static class Form {
        @NotBlank(message = "{" + KEY + "}")
        private final String agentCode;

        Form(String agentCode) {
            this.agentCode = agentCode;
        }
    }
}
