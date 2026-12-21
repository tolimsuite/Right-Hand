package cn.tolim.righthand.mgt.config.test.tester;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.communal.config.test.ConfigConnectivityTester;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.communal.integration.sms.utils.SmsBaoResponseCodes;
import cn.tolim.righthand.support.i18n.Messages;
import com.aliyun.dysmsapi20170525.models.QuerySmsSignListRequest;
import com.aliyun.dysmsapi20170525.models.QuerySmsSignListResponse;
import com.aliyun.teaopenapi.models.Config;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import com.tencentcloudapi.sms.v20190711.SmsClient;
import com.tencentcloudapi.sms.v20190711.models.DescribeSmsSignListRequest;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class SmsConnectivityTester implements ConfigConnectivityTester {

    private static final String SMS_BAO_QUERY_ENDPOINT = "https://www.smsbao.com/query";

    private static final int SMS_BAO_TIMEOUT_MS = 8000;

    @Override
    public String testKey() {
        return "sms";
    }

    @Override
    public ConfigTestResult test(ConfigTestRequest request) {
        Map<String, Object> payload = request.getPayload();
        String endpoint = TesterPayloads.str(payload, "endpoint");
        String provider = resolveProvider(TesterPayloads.str(payload, "provider"), endpoint);
        if ("smsbao".equals(provider)) {
            return testSmsBao(payload);
        }
        String accessKeyId = TesterPayloads.str(payload, "accessKeyId");
        String accessKeySecret = TesterPayloads.str(payload, "accessKeySecret");

        if (StrUtil.hasBlank(accessKeyId, accessKeySecret)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.1"));
        }

        try {
            if ("tencent".equals(provider)) {
                return testTencent(payload, accessKeyId, accessKeySecret, endpoint);
            }
            return testAliyun(accessKeyId, accessKeySecret, endpoint);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.1", provider, e.getMessage()), e);
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.2"),
                    "provider=" + provider + "; " + e.getClass().getSimpleName() + ": "
                            + StrUtil.trimToEmpty(e.getMessage()));
        }
    }

    private ConfigTestResult testSmsBao(Map<String, Object> payload) {
        String username = TesterPayloads.str(payload, "smsBaoUsername");
        String apiKey = TesterPayloads.str(payload, "smsBaoApiKey");
        if (StrUtil.hasBlank(username, apiKey)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.3"));
        }
        try (HttpResponse response = HttpRequest.get(SMS_BAO_QUERY_ENDPOINT)
                .form(Map.of("u", username, "p", apiKey))
                .setConnectionTimeout(SMS_BAO_TIMEOUT_MS)
                .setReadTimeout(SMS_BAO_TIMEOUT_MS)
                .execute()) {
            String body = StrUtil.trimToEmpty(response.body());
            if (response.isOk() && SmsBaoResponseCodes.isSuccess(body)) {
                ConfigTestResult result = ConfigTestResult.ok(
                        Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"),
                        "smsbao");
                result.setDetails("provider=smsbao; query=ok");
                return result;
            }
            String message = response.isOk() ? SmsBaoResponseCodes.describe(body) : "短信宝连接失败";
            log.warn(Messages.get(
                    "log.mgt.config.test.tester.sms_connectivity_tester.2",
                    response.getStatus(),
                    SmsBaoResponseCodes.firstLine(body)));
            return failWithDetails(
                    message,
                    "provider=smsbao; status=" + response.getStatus() + "; code="
                            + SmsBaoResponseCodes.firstLine(body));
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.test.tester.sms_connectivity_tester.3",
                    e.getClass().getSimpleName()));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.4"),
                    "provider=smsbao; " + e.getClass().getSimpleName());
        }
    }

    private ConfigTestResult testAliyun(String accessKeyId, String accessKeySecret, String endpoint) {
        String realEndpoint = StrUtil.blankToDefault(endpoint, "dysmsapi.aliyuncs.com");
        String details = "provider=aliyun, endpoint=" + realEndpoint;
        try {
            Config config = new Config()
                    .setAccessKeyId(accessKeyId)
                    .setAccessKeySecret(accessKeySecret)
                    .setEndpoint(realEndpoint);
            com.aliyun.dysmsapi20170525.Client client = new com.aliyun.dysmsapi20170525.Client(config);

            QuerySmsSignListResponse response = client.querySmsSignList(new QuerySmsSignListRequest());
            String code = response.getBody() == null
                    ? ""
                    : StrUtil.trimToEmpty(response.getBody().getCode());
            if ("OK".equalsIgnoreCase(code)) {
                ConfigTestResult result = ConfigTestResult.ok(
                        Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"),
                        "aliyun");
                result.setDetails(details + "; code=OK");
                return result;
            }
            if (isCredentialError(code)) {
                log.warn(Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.4", code));
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.5"),
                        details + "; code=" + code);
            }
            ConfigTestResult result = ConfigTestResult.ok(
                    Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"), "aliyun");
            result.setDetails(details + "; code=" + code);
            return result;
        } catch (Exception e) {
            String msg = StrUtil.trimToEmpty(e.getMessage());
            if (isCredentialError(msg)) {
                log.warn(Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.5", msg));
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.5"),
                        details + "; " + e.getClass().getSimpleName());
            }
            log.error(Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.6", msg));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.6"),
                    details + "; " + e.getClass().getSimpleName());
        }
    }

    private ConfigTestResult testTencent(
            Map<String, Object> payload, String accessKeyId, String accessKeySecret, String endpoint) {
        String region = TesterPayloads.str(payload, "region", "ap-guangzhou");
        String realEndpoint = StrUtil.blankToDefault(endpoint, "sms.tencentcloudapi.com");
        String details = StrUtil.format("provider=tencent, endpoint={}, region={}", realEndpoint, region);
        try {
            Credential credential = new Credential(accessKeyId, accessKeySecret);
            HttpProfile httpProfile = new HttpProfile();
            httpProfile.setEndpoint(realEndpoint);
            httpProfile.setConnTimeout(5);
            ClientProfile clientProfile = new ClientProfile();
            clientProfile.setHttpProfile(httpProfile);
            SmsClient client = new SmsClient(credential, region, clientProfile);

            DescribeSmsSignListRequest req = new DescribeSmsSignListRequest();
            req.setSignIdSet(new Long[] {1L});
            req.setInternational(0L);
            client.DescribeSmsSignList(req);

            ConfigTestResult result = ConfigTestResult.ok(
                    Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"), "tencent");
            result.setDetails(details + "; describe=ok");
            return result;
        } catch (TencentCloudSDKException e) {
            String errorCode = StrUtil.trimToEmpty(e.getErrorCode());
            if (isCredentialError(errorCode)) {
                log.warn(Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.7", errorCode));
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.5"),
                        details + "; errorCode=" + errorCode);
            }
            ConfigTestResult result = ConfigTestResult.ok(
                    Messages.get("message.communal.moderation.tencent.tencent_image_moderation_client.1"), "tencent");
            result.setDetails(details + "; errorCode=" + errorCode);
            return result;
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.test.tester.sms_connectivity_tester.8", e.getMessage()));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.sms_connectivity_tester.6"),
                    details + "; " + e.getClass().getSimpleName());
        }
    }

    private String resolveProvider(String provider, String endpoint) {
        String value = StrUtil.blankToDefault(provider, "").trim().toLowerCase(Locale.ROOT);
        if (value.contains("smsbao")) {
            return "smsbao";
        }
        if (value.contains("tencent") || value.contains("qcloud")) {
            return "tencent";
        }
        if (value.contains("aliyun") || value.contains("ali")) {
            return "aliyun";
        }
        if (StrUtil.isNotBlank(endpoint) && endpoint.toLowerCase().contains("tencent")) {
            return "tencent";
        }
        return "aliyun";
    }

    private boolean isCredentialError(String codeOrMsg) {
        if (StrUtil.isBlank(codeOrMsg)) {
            return false;
        }
        String lower = codeOrMsg.toLowerCase();
        return lower.contains("accesskey")
                || lower.contains("access_key")
                || lower.contains("signature")
                || lower.contains("authfailure")
                || lower.contains("unauthorized")
                || lower.contains("forbidden")
                || lower.contains("invalidaccesskeyid")
                || lower.contains("secretid");
    }

    private ConfigTestResult failWithDetails(String message, String details) {
        ConfigTestResult result = ConfigTestResult.fail(message);
        result.setDetails(details);
        return result;
    }
}
