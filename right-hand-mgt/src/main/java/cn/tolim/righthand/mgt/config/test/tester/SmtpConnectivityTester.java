package cn.tolim.righthand.mgt.config.test.tester;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.config.test.ConfigConnectivityTester;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import java.util.Map;
import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class SmtpConnectivityTester implements ConfigConnectivityTester {

    private static final String TIMEOUT_MS = "5000";

    @Override
    public String testKey() {
        return "smtp";
    }

    @Override
    public ConfigTestResult test(ConfigTestRequest request) {
        Map<String, Object> payload = request.getPayload();
        String host = TesterPayloads.str(payload, "host");
        boolean ssl = TesterPayloads.bool(payload, "ssl", true);
        int port = TesterPayloads.integer(payload, "port", ssl ? 465 : 25);
        String username = TesterPayloads.str(payload, "username");
        String password = TesterPayloads.str(payload, "password");

        if (StrUtil.isBlank(host)) {
            return ConfigTestResult.fail("请填写SMTP主机");
        }

        String details = StrUtil.format("host={}, port={}, ssl={}, username={}", host, port, ssl, username);

        Transport transport = null;
        try {
            Properties props = new Properties();
            props.put("mail.smtp.host", host);
            props.put("mail.smtp.port", String.valueOf(port));
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
            props.put("mail.smtp.timeout", TIMEOUT_MS);
            props.put("mail.smtp.writetimeout", TIMEOUT_MS);
            if (ssl) {
                props.put("mail.smtp.ssl.enable", "true");
            }

            Session session = Session.getInstance(props);
            transport = session.getTransport("smtp");
            transport.connect(host, port, username, password);

            ConfigTestResult result = ConfigTestResult.ok("连接成功");
            result.setDetails(details);
            return result;
        } catch (AuthenticationFailedException e) {
            log.warn("SMTP连通性测试鉴权失败: host={}, port={}", host, port);
            return failWithDetails("邮箱账号或授权码错误", details + "; " + e.getClass().getSimpleName());
        } catch (MessagingException e) {
            log.error("SMTP连通性测试连接失败: host={}, port={}, err={}", host, port, e.getMessage());
            return failWithDetails(
                    "SMTP端口不通",
                    details + "; " + e.getClass().getSimpleName() + ": " + StrUtil.trimToEmpty(e.getMessage()));
        } catch (Exception e) {
            log.error("SMTP连通性测试未知异常: host={}, err={}", host, e.getMessage(), e);
            return failWithDetails("邮箱配置测试失败", details + "; " + e.getClass().getSimpleName());
        } finally {
            closeQuietly(transport);
        }
    }

    private void closeQuietly(Transport transport) {
        if (transport == null) {
            return;
        }
        try {
            if (transport.isConnected()) {
                transport.close();
            }
        } catch (MessagingException e) {
            log.warn("SMTP连通性测试关闭连接异常: {}", e.getMessage());
        }
    }

    private ConfigTestResult failWithDetails(String message, String details) {
        ConfigTestResult result = ConfigTestResult.fail(message);
        result.setDetails(details);
        return result;
    }
}
