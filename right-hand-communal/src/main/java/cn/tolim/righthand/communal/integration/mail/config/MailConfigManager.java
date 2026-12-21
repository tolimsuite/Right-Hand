package cn.tolim.righthand.communal.integration.mail.config;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.mail.utils.MailAccount;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MailConfigManager {

    private final ConfigService configService;

    @Getter
    private final Map<String, String> configCache = new HashMap<>();

    @Getter
    private MailAccount currentMailAccount;

    private volatile boolean initialized = false;

    public void init() {
        if (!initialized) {
            refresh();
        }
    }

    public void refresh() {
        log.info(Messages.get("log.communal.integration.mail.config.mail_config_manager.1"));

        Map<String, String> allConfig = configService.getConfigValues("mail");
        configCache.clear();
        if (allConfig != null) {
            configCache.putAll(allConfig);
        }

        currentMailAccount = buildMailAccount();

        initialized = true;
        log.info(Messages.get(
                "log.communal.integration.mail.config.mail_config_manager.2",
                currentMailAccount.getHost(),
                currentMailAccount.getFrom()));
    }

    public MailAccount getMailAccount() {
        init();
        return currentMailAccount;
    }

    public boolean isEnabled() {
        init();
        return Boolean.parseBoolean(getCacheValue("enabled", "false"));
    }

    public Map<String, String> getCurrentConfig() {
        init();
        Map<String, String> result = new HashMap<>(configCache);
        if (result.containsKey("pass")) {
            String pass = result.get("pass");
            if (pass != null && pass.length() > 2) {
                result.put("pass", pass.substring(0, 2) + "****");
            }
        }
        return result;
    }

    private String getCacheValue(String key, String defaultValue) {
        String value = configCache.get(key);
        return value != null ? value : defaultValue;
    }

    private int getCacheInt(String key, int defaultValue) {
        String value = configCache.get(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private MailAccount buildMailAccount() {
        MailAccount account = new MailAccount();
        account.setHost(getCacheValue("host", ""));
        account.setPort(getCacheInt("port", 465));
        account.setAuth(true);
        account.setFrom(getCacheValue("from", ""));
        account.setUser(getCacheValue("user", ""));
        account.setPass(getCacheValue("pass", ""));
        account.setSocketFactoryPort(getCacheInt("port", 465));
        account.setStarttlsEnable(true);
        account.setSslEnable(true);
        account.setTimeout(0);
        account.setConnectionTimeout(0);
        return account;
    }
}
