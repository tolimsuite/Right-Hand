package cn.tolim.righthand.communal.integration.sms.core;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.communal.integration.sms.config.properties.SmsProperties;
import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import cn.tolim.righthand.communal.integration.sms.exception.SmsException;
import cn.tolim.righthand.communal.integration.sms.utils.SmsBaoResponseCodes;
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
                log.error(
                        "短信宝发送失败: phone={}, status={}, code={}",
                        LogSanitizer.maskPhone(phones),
                        response.getStatus(),
                        SmsBaoResponseCodes.firstLine(body));
            }
            return SmsResult.builder()
                    .isSuccess(success)
                    .message(message)
                    .response(SmsBaoResponseCodes.firstLine(body))
                    .build();
        } catch (Exception e) {
            log.error(
                    "短信宝请求异常: phone={}, exception={}",
                    LogSanitizer.maskPhone(phones),
                    e.getClass().getSimpleName());
            throw new SmsException("短信发送失败");
        }
    }

    private void validateConfig(String phones) {
        if (StrUtil.isBlank(phones)) {
            log.info("短信宝发送失败: 手机号为空");
            throw new SmsException("手机号不能为空");
        }
        if (StrUtil.hasBlank(properties.getSmsBaoUsername(), properties.getSmsBaoApiKey())) {
            log.info("短信宝发送失败: 账号或密钥未配置");
            throw new SmsException("短信宝配置不全");
        }
    }

    static String renderContent(String template, Map<String, String> param) {
        if (StrUtil.isBlank(template)) {
            log.info("短信宝发送失败: 内容模板为空");
            throw new SmsException("短信模板不能为空");
        }
        String content = template;
        if (param != null) {
            for (Map.Entry<String, String> entry : param.entrySet()) {
                String placeholder = "{" + entry.getKey() + "}";
                content = content.replace(placeholder, StrUtil.nullToEmpty(entry.getValue()));
            }
        }
        if (content.matches("(?s).*\\{[A-Za-z_][A-Za-z0-9_]*}.*")) {
            log.info("短信宝发送失败: 内容模板存在未替换占位符");
            throw new SmsException("短信模板参数缺失");
        }
        return content;
    }
}
