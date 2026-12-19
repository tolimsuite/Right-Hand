package cn.tolim.righthand.communal.integration.mail.utils;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.mail.core.MailTemplateFactory;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import jakarta.mail.Authenticator;
import jakarta.mail.Session;
import java.io.File;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class MailUtils {

    public static MailAccount getMailAccount() {
        return SpringUtils.getBean(MailTemplateFactory.class).getMailAccount();
    }

    public static MailAccount getMailAccount(String from, String user, String pass) {
        MailAccount account = getMailAccount();
        account.setFrom(StringUtils.blankToDefault(from, account.getFrom()));
        account.setUser(StringUtils.blankToDefault(user, account.getUser()));
        account.setPass(StringUtils.blankToDefault(pass, account.getPass()));
        return account;
    }

    public static String sendText(String to, String subject, String content, File... files) {
        return send(to, subject, content, false, files);
    }

    public static String sendHtml(String to, String subject, String content, File... files) {
        return send(to, subject, content, true, files);
    }

    public static String send(String to, String subject, String content, boolean isHtml, File... files) {
        return send(splitAddress(to), subject, content, isHtml, files);
    }

    public static String send(
            String to, String cc, String bcc, String subject, String content, boolean isHtml, File... files) {
        return send(splitAddress(to), splitAddress(cc), splitAddress(bcc), subject, content, isHtml, files);
    }

    public static String sendText(Collection<String> tos, String subject, String content, File... files) {
        return send(tos, subject, content, false, files);
    }

    public static String sendHtml(Collection<String> tos, String subject, String content, File... files) {
        return send(tos, subject, content, true, files);
    }

    public static String send(Collection<String> tos, String subject, String content, boolean isHtml, File... files) {
        return send(tos, null, null, subject, content, isHtml, files);
    }

    public static String send(
            Collection<String> tos,
            Collection<String> ccs,
            Collection<String> bccs,
            String subject,
            String content,
            boolean isHtml,
            File... files) {
        return send(getMailAccount(), true, tos, ccs, bccs, subject, content, null, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount, String to, String subject, String content, boolean isHtml, File... files) {
        return send(mailAccount, splitAddress(to), subject, content, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount,
            Collection<String> tos,
            String subject,
            String content,
            boolean isHtml,
            File... files) {
        return send(mailAccount, tos, null, null, subject, content, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount,
            Collection<String> tos,
            Collection<String> ccs,
            Collection<String> bccs,
            String subject,
            String content,
            boolean isHtml,
            File... files) {
        return send(mailAccount, false, tos, ccs, bccs, subject, content, null, isHtml, files);
    }

    public static String sendHtml(
            String to, String subject, String content, Map<String, InputStream> imageMap, File... files) {
        return send(to, subject, content, imageMap, true, files);
    }

    public static String send(
            String to,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(splitAddress(to), subject, content, imageMap, isHtml, files);
    }

    public static String send(
            String to,
            String cc,
            String bcc,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(splitAddress(to), splitAddress(cc), splitAddress(bcc), subject, content, imageMap, isHtml, files);
    }

    public static String sendHtml(
            Collection<String> tos, String subject, String content, Map<String, InputStream> imageMap, File... files) {
        return send(tos, subject, content, imageMap, true, files);
    }

    public static String send(
            Collection<String> tos,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(tos, null, null, subject, content, imageMap, isHtml, files);
    }

    public static String send(
            Collection<String> tos,
            Collection<String> ccs,
            Collection<String> bccs,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(getMailAccount(), true, tos, ccs, bccs, subject, content, imageMap, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount,
            String to,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(mailAccount, splitAddress(to), subject, content, imageMap, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount,
            Collection<String> tos,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(mailAccount, tos, null, null, subject, content, imageMap, isHtml, files);
    }

    public static String send(
            MailAccount mailAccount,
            Collection<String> tos,
            Collection<String> ccs,
            Collection<String> bccs,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        return send(mailAccount, false, tos, ccs, bccs, subject, content, imageMap, isHtml, files);
    }

    public static Session getSession(MailAccount mailAccount, boolean isSingleton) {
        Authenticator authenticator = null;
        if (mailAccount.isAuth()) {
            authenticator = new UserPassAuthenticator(mailAccount.getUser(), mailAccount.getPass());
        }

        return isSingleton
                ? Session.getDefaultInstance(mailAccount.getSmtpProps(), authenticator)
                : Session.getInstance(mailAccount.getSmtpProps(), authenticator);
    }

    private static String send(
            MailAccount mailAccount,
            boolean useGlobalSession,
            Collection<String> tos,
            Collection<String> ccs,
            Collection<String> bccs,
            String subject,
            String content,
            Map<String, InputStream> imageMap,
            boolean isHtml,
            File... files) {
        final Mail mail = Mail.create(mailAccount).setUseGlobalSession(useGlobalSession);

        if (CollUtil.isNotEmpty(ccs)) {
            mail.setCcs(ccs.toArray(new String[0]));
        }
        if (CollUtil.isNotEmpty(bccs)) {
            mail.setBccs(bccs.toArray(new String[0]));
        }

        mail.setTos(tos.toArray(new String[0]));
        mail.setTitle(subject);
        mail.setContent(content);
        mail.setHtml(isHtml);
        mail.setFiles(files);

        if (MapUtil.isNotEmpty(imageMap)) {
            for (Map.Entry<String, InputStream> entry : imageMap.entrySet()) {
                mail.addImage(entry.getKey(), entry.getValue());
                IoUtil.close(entry.getValue());
            }
        }

        return mail.send();
    }

    private static List<String> splitAddress(String addresses) {
        if (StrUtil.isBlank(addresses)) {
            return null;
        }

        List<String> result;
        if (StrUtil.contains(addresses, CharUtil.COMMA)) {
            result = StrUtil.splitTrim(addresses, CharUtil.COMMA);
        } else if (StrUtil.contains(addresses, ';')) {
            result = StrUtil.splitTrim(addresses, ';');
        } else {
            result = CollUtil.newArrayList(addresses);
        }
        return result;
    }
}
