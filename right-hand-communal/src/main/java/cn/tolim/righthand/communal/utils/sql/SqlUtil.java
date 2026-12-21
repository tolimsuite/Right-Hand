package cn.tolim.righthand.communal.utils.sql;

import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.UtilException;
import cn.tolim.righthand.support.i18n.Messages;

public class SqlUtil {
    public static String SQL_REGEX =
            "\u000B|and |extractvalue|updatexml|sleep|information_schema|exec |insert |select |delete |update |drop |count |chr |mid |master |truncate |char |declare |or |union |like |+|/*|user()";

    public static String SQL_PATTERN = "[a-zA-Z0-9_\\ \\,\\.]+";

    private static final int ORDER_BY_MAX_LENGTH = 500;

    public static String escapeOrderBySql(String value) {
        if (StringUtils.isNotEmpty(value) && !isValidOrderBySql(value)) {
            throw new UtilException(Messages.get("error.communal.utils.sql.sql_util.1"));
        }
        if (StringUtils.length(value) > ORDER_BY_MAX_LENGTH) {
            throw new UtilException(Messages.get("error.communal.utils.sql.sql_util.2"));
        }
        return value;
    }

    public static boolean isValidOrderBySql(String value) {
        return value.matches(SQL_PATTERN);
    }

    public static void filterKeyword(String value) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        String[] sqlKeywords = StringUtils.split(SQL_REGEX, "\\|");
        for (String sqlKeyword : sqlKeywords) {
            if (StringUtils.indexOfIgnoreCase(value, sqlKeyword) > -1) {
                throw new UtilException(Messages.get("error.communal.utils.sql.sql_util.3"));
            }
        }
    }
}
