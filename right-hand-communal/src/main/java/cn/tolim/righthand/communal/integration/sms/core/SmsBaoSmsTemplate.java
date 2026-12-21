package cn.tolim.righthand.communal.integration.sms.core;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.communal.integration.sms.config.properties.SmsProperties;
import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import cn.tolim.righthand.communal.integration.sms.exception.SmsException;
import cn.tolim.righthand.communal.integration.sms.utils.SmsBaoResponseCodes;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.util.LogSanitizer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class SmsBaoSmsTemplate implements SmsTemplate {

    private static final String SEND_ENDPOINT = "https://api.smsbao.com/sms";

    private static final int CONNECT_TIMEOUT_MS = 5000;

    private static final int READ_TIMEOUT_MS = 10000;

    private final SmsProperties properties;

    public SmsBaoSmsTemplate(SmsProperties properties) {
        this.properties = properties;
    }

    @Override
    public SmsResult send(String phones, String templateId, Map<String, String> param) {
        validateConfig(phones);
        String contentTemplate = StrUtil.blankToDefault(templateId, properties.getSmsBaoContentTemplate());
        String content = renderContent(contentTemplate, param);

        Map<String, Object> query = new LinkedHashMap<>();
        query.put("u", properties.getSmsBaoUsername().trim());
        query.put("p", properties.getSmsBaoApiKey().trim());
        if (StrUtil.isNotBlank(properties.getSmsBaoProductId())) {
            query.put("g", properties.getSmsBaoProductId().trim());
        }
        query.put("m", phones.trim());
        query.put("c", content);

        try (HttpResponse response = HttpRequest.get(SEND_ENDPOINT)
                .charset(StandardCharsets.UTF_8)
                .form(query)
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .execute()) {
            String body = StrUtil.trimToEmpty(response.body());
            boolean success = response.isOk() && SmsBaoResponseCodes.isSuccess(body);
            String message = success ? "短信宝已受理" : response.isOk() ? SmsBaoResponseCodes.describe(body) : "短信宝连接失败";
            if (!success) {
                log.error(Messages.get(
                        "log.communal.integration.sms.core.sms_bao_sms_template.1",
                        LogSanitizer.maskPhone(phones),
                        response.getStatus(),
                        SmsBaoResponseCodes.firstLine(body)));
            }
            return SmsResult.builder()
                    .isSuccess(success)
                    .message(message)
                    .response(SmsBaoResponseCodes.firstLine(body))
                    .build();
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.communal.integration.sms.core.sms_bao_sms_template.2",
                    LogSanitizer.maskPhone(phones),
                    e.getClass().getSimpleName()));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_bao_sms_template.1"));
        }
    }

    private void validateConfig(String phones) {
        if (StrUtil.isBlank(phones)) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_bao_sms_template.3"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.aliyun_sms_template.1"));
        }
        if (StrUtil.hasBlank(properties.getSmsBaoUsername(), properties.getSmsBaoApiKey())) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_bao_sms_template.4"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_bao_sms_template.2"));
        }
    }

    static String renderContent(String template, Map<String, String> param) {
        if (StrUtil.isBlank(template)) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_bao_sms_template.5"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_bao_sms_template.3"));
        }
        String content = template;
        if (param != null) {
            for (Map.Entry<String, String> entry : param.entrySet()) {
                String placeholder = "{" + entry.getKey() + "}";
                content = content.replace(placeholder, StrUtil.nullToEmpty(entry.getValue()));
            }
        }
        if (content.matches("(?s).*\\{[A-Za-z_][A-Za-z0-9_]*}.*")) {
            log.info(Messages.get("log.communal.integration.sms.core.sms_bao_sms_template.6"));
            throw new SmsException(Messages.get("error.communal.integration.sms.core.sms_bao_sms_template.4"));
        }
        return content;
    }
}
