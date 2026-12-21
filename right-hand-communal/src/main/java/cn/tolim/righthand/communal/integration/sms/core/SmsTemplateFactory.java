package cn.tolim.righthand.communal.integration.sms.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.sms.config.SmsConfigManager;
import cn.tolim.righthand.communal.integration.sms.config.properties.SmsProperties;
import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import cn.tolim.righthand.communal.integration.sms.exception.SmsException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SmsTemplateFactory {

    private final SmsConfigManager smsConfigManager;

    private volatile SmsTemplate currentTemplate;

    private volatile String currentConfigSignature;

    public SmsTemplate getTemplate() {
        SmsProperties properties = smsConfigManager.getSmsProperties();

        if (!Boolean.TRUE.equals(properties.getEnabled())) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.1"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_template_factory.1"));
        }

        String providerType = normalizeProviderType(smsConfigManager.getProviderType());
        String signature = buildSignature(providerType, properties);

        if (!signature.equals(currentConfigSignature)) {
            synchronized (this) {
                if (!signature.equals(currentConfigSignature)) {
                    currentTemplate = createTemplate(providerType, properties);
                    currentConfigSignature = signature;
                    log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.2", providerType));
                }
            }
        }

        return currentTemplate;
    }

    public SmsResult send(String phones, String templateId, Map<String, String> param) {
        return getTemplate().send(phones, templateId, param);
    }

    public SmsResult sendCode(String phone, String code) {
        if (StrUtil.hasBlank(phone, code)) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.3"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_template_factory.2"));
        }
        if ("smsbao".equals(normalizeProviderType(smsConfigManager.getProviderType()))) {
            return send(phone, "", Map.of("code", code));
        }
        String templateId = smsConfigManager.getDefaultTemplateId();
        if (StrUtil.isBlank(templateId)) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.4"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_template_factory.3"));
        }
        String paramName = smsConfigManager.getCodeParamName();
        return send(phone, templateId, Map.of(paramName, code));
    }

    public void refresh() {
        smsConfigManager.refresh();
        currentTemplate = null;
        currentConfigSignature = null;
        log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.5"));
    }

    public Map<String, String> getCurrentConfig() {
        return smsConfigManager.getCurrentConfig();
    }

    private SmsTemplate createTemplate(String providerType, SmsProperties properties) {
        log.info(Messages.get("log.communal.integration.sms.core.sms_template_factory.6", providerType));

        switch (providerType) {
            case "aliyun":
                checkClassExists("com.aliyun.dysmsapi20170525.Client", "aliyun");
                return new AliyunSmsTemplate(properties);
            case "tencent":
                checkClassExists("com.tencentcloudapi.sms.v20190711.SmsClient", "tencent");
                return new TencentSmsTemplate(properties);
            case "smsbao":
                return new SmsBaoSmsTemplate(properties);
            default:
                log.error(Messages.get("log.communal.integration.sms.core.sms_template_factory.7", providerType));
                throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_template_factory.4"));
        }
    }

    private void checkClassExists(String className, String providerType) {
        try {
            Class.forName(className);
        } catch (ClassNotFoundException e) {
            log.error(
                    Messages.get("log.communal.integration.sms.core.sms_template_factory.8", providerType, className));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_template_factory.5"));
        }
    }

    private String normalizeProviderType(String providerType) {
        return StrUtil.blankToDefault(providerType, "aliyun").trim().toLowerCase(Locale.ROOT);
    }

    private String buildSignature(String providerType, SmsProperties properties) {
        return String.valueOf(Objects.hash(
                providerType,
                properties.getEndpoint(),
                properties.getAccessKeyId(),
                properties.getAccessKeySecret(),
                properties.getSignName(),
                properties.getSdkAppId(),
                properties.getSmsBaoUsername(),
                properties.getSmsBaoApiKey(),
                properties.getSmsBaoProductId(),
                properties.getSmsBaoContentTemplate()));
    }
}
