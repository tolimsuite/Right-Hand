package cn.tolim.righthand.communal.integration.sms.utils;

import cn.hutool.core.util.StrUtil;
import java.util.Map;

public final class SmsBaoResponseCodes {

    private static final String SUCCESS_CODE = "0";

    private static final Map<String, String> CODE_MESSAGES = Map.of(
            "0", "操作成功",
            "30", "短信宝密钥错误",
            "40", "短信宝账号不存在",
            "41", "短信宝余额不足",
            "43", "短信宝IP受限",
            "50", "短信内容含敏感词",
            "51", "手机号码不正确");

    private SmsBaoResponseCodes() {}

    public static String firstLine(String responseBody) {
        if (StrUtil.isBlank(responseBody)) {
            return "";
        }
        String normalized = responseBody.trim();
        int lineFeedIndex = normalized.indexOf('\n');
        int carriageReturnIndex = normalized.indexOf('\r');
        int newlineIndex;
        if (lineFeedIndex < 0) {
            newlineIndex = carriageReturnIndex;
        } else if (carriageReturnIndex < 0) {
            newlineIndex = lineFeedIndex;
        } else {
            newlineIndex = Math.min(lineFeedIndex, carriageReturnIndex);
        }
        String firstLine = newlineIndex >= 0 ? normalized.substring(0, newlineIndex) : normalized;
        return firstLine.trim();
    }

    public static boolean isSuccess(String responseBody) {
        return SUCCESS_CODE.equals(firstLine(responseBody));
    }

    public static String describe(String responseBody) {
        String code = firstLine(responseBody);
        if (StrUtil.isBlank(code)) {
            return "短信宝响应为空";
        }
        return CODE_MESSAGES.getOrDefault(code, "短信宝返回错误：" + code);
    }
}
