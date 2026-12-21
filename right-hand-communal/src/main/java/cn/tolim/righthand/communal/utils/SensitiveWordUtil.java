package cn.tolim.righthand.communal.utils;

import cn.tolim.righthand.support.i18n.Messages;
import com.github.houbb.sensitive.word.bs.SensitiveWordBs;
import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class SensitiveWordUtil {

    private static SensitiveWordBs sensitiveWordBs;

    public static void setSensitiveWordBs(SensitiveWordBs bs) {
        SensitiveWordUtil.sensitiveWordBs = bs;
    }

    public static boolean contains(String text) {
        if (sensitiveWordBs != null) {
            return sensitiveWordBs.contains(text);
        }
        return SensitiveWordHelper.contains(text);
    }

    public static String findFirst(String text) {
        if (sensitiveWordBs != null) {
            return sensitiveWordBs.findFirst(text);
        }
        return SensitiveWordHelper.findFirst(text);
    }

    public static List<String> findAll(String text) {
        if (sensitiveWordBs != null) {
            return sensitiveWordBs.findAll(text);
        }
        return SensitiveWordHelper.findAll(text);
    }

    public static String replace(String text) {
        if (sensitiveWordBs != null) {
            return sensitiveWordBs.replace(text);
        }
        return SensitiveWordHelper.replace(text);
    }

    public static String replace(String text, char ch) {
        return SensitiveWordHelper.replace(text, ch);
    }

    public static Set<String> tags(String word) {
        if (sensitiveWordBs != null) {
            return sensitiveWordBs.tags(word);
        }
        return Set.of();
    }

    public static List<String> check(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        return findAll(text);
    }

    public static void checkAndThrow(String text, String fieldName) {
        List<String> sensitiveWords = check(text);
        if (!sensitiveWords.isEmpty()) {
            throw new cn.tolim.righthand.support.exception.ServiceException(String.format(
                    Messages.get("error.communal.utils.sensitive_word_util.1"),
                    fieldName,
                    String.join(", ", sensitiveWords)));
        }
    }
}
