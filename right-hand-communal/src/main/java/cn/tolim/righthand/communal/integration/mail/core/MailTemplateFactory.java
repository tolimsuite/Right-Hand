package cn.tolim.righthand.communal.integration.mail.core;

import cn.tolim.righthand.communal.integration.mail.config.MailConfigManager;
import cn.tolim.righthand.communal.integration.mail.utils.MailAccount;
import cn.tolim.righthand.communal.integration.mail.utils.MailException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.File;
import java.util.Collection;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MailTemplateFactory {

    private final MailConfigManager mailConfigManager;

    public MailAccount getMailAccount() {
        if (!mailConfigManager.isEnabled()) {
            throw new MailException(Messages.get("error.communal.integration.mail.core.mail_template_factory.1"));
        }
        return mailConfigManager.getMailAccount();
    }

    public void refresh() {
        mailConfigManager.refresh();
        log.info(Messages.get("log.communal.integration.mail.core.mail_template_factory.1"));
    }

    public Map<String, String> getCurrentConfig() {
        return mailConfigManager.getCurrentConfig();
    }

    public String sendText(String to, String subject, String content) {
        return send(to, subject, content, false);
    }

    public String sendHtml(String to, String subject, String content) {
        return send(to, subject, content, true);
    }

    public String send(String to, String subject, String content, boolean isHtml) {
        return MailUtils.send(getMailAccount(), to, subject, content, isHtml);
    }

    public String send(String to, String subject, String content, boolean isHtml, File... files) {
        return MailUtils.send(getMailAccount(), to, subject, content, isHtml, files);
    }

    public String send(Collection<String> tos, String subject, String content, boolean isHtml) {
        return MailUtils.send(getMailAccount(), tos, subject, content, isHtml);
    }

    private static class MailUtils {
        static String send(
                MailAccount account, String to, String subject, String content, boolean isHtml, File... files) {
            return cn.tolim.righthand.communal.integration.mail.utils.MailUtils.send(
                    account, to, subject, content, isHtml, files);
        }

        static String send(
                MailAccount account, Collection<String> tos, String subject, String content, boolean isHtml) {
            return cn.tolim.righthand.communal.integration.mail.utils.MailUtils.send(
                    account, tos, subject, content, isHtml);
        }
    }
}
