package cn.tolim.righthand.support.result;

import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.util.UserFacingErrorMessage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Objects;

public class AjaxResult extends HashMap<String, Object> {
    private static final long serialVersionUID = 1L;

    public static final String CODE_TAG = "code";

    public static final String MSG_TAG = "msg";

    public static final String DATA_TAG = "data";

    private static final String DEFAULT_SUCCESS_MESSAGE = "操作成功";
    private static final String DEFAULT_ERROR_MESSAGE = "操作失败";

    private static final String[] PROVIDER_QUOTA_MESSAGE_TOKENS = {
        "模型余额",
        "模型额度",
        "模型免费额度",
        "服务额度不足",
        "供应商余额",
        "供应商额度",
        "服务商余额",
        "服务商额度",
        "上游账户余额",
        "insufficient credits",
        "insufficient balance",
        "quota exhausted",
        "quota exceeded"
    };

    private static final String[] PROVIDER_INTERNAL_MESSAGE_TOKENS = {
        "上游账号不可用",
        "上游账户不可用",
        "模型认证失败",
        "模型鉴权失败",
        "上游认证失败",
        "上游鉴权失败",
        "invalid api key",
        "incorrect api key",
        "api key not valid"
    };

    private static final String PROVIDER_QUOTA_MESSAGE = "模型额度不足，请联系管理员";
    private static final String PROVIDER_UNAVAILABLE_MESSAGE = "当前生成服务暂不可用";

    public AjaxResult() {}

    public AjaxResult(int code, String msg) {
        super.put(CODE_TAG, code);
        super.put(MSG_TAG, code == HttpStatus.SUCCESS ? msg : sanitizeErrorMessage(msg));
    }

    public AjaxResult(int code, String msg, Object data) {
        super.put(CODE_TAG, code);
        super.put(MSG_TAG, code == HttpStatus.SUCCESS ? msg : sanitizeErrorMessage(msg));
        super.put(DATA_TAG, data);
    }

    public static AjaxResult success() {
        return AjaxResult.success(DEFAULT_SUCCESS_MESSAGE);
    }

    public static AjaxResult success(Object data) {
        return AjaxResult.success(DEFAULT_SUCCESS_MESSAGE, data);
    }

    public static AjaxResult success(String msg) {
        return AjaxResult.success(msg, null);
    }

    public static AjaxResult success(String msg, Object data) {
        return new AjaxResult(HttpStatus.SUCCESS, msg, data);
    }

    public static AjaxResult warn(String msg) {
        return AjaxResult.warn(msg, null);
    }

    public static AjaxResult warn(String msg, Object data) {
        return new AjaxResult(HttpStatus.WARN, msg, data);
    }

    public static AjaxResult error() {
        return AjaxResult.error(DEFAULT_ERROR_MESSAGE);
    }

    public static AjaxResult error(String msg) {
        return AjaxResult.error(msg, null);
    }

    public static AjaxResult error(String msg, Object data) {
        return new AjaxResult(HttpStatus.ERROR, msg, data);
    }

    public static AjaxResult error(int code, String msg) {
        return new AjaxResult(code, msg, null);
    }

    private static String sanitizeErrorMessage(String message) {
        if (Objects.isNull(message)) {
            return UserFacingErrorMessage.localize(null, DEFAULT_ERROR_MESSAGE);
        }
        String lowerMessage = message.toLowerCase(Locale.ROOT);
        for (String token : PROVIDER_QUOTA_MESSAGE_TOKENS) {
            if (lowerMessage.contains(token)) {
                return PROVIDER_QUOTA_MESSAGE;
            }
        }
        for (String token : PROVIDER_INTERNAL_MESSAGE_TOKENS) {
            if (lowerMessage.contains(token)) {
                return PROVIDER_UNAVAILABLE_MESSAGE;
            }
        }
        return UserFacingErrorMessage.localize(message, DEFAULT_ERROR_MESSAGE);
    }

    public boolean isSuccess() {
        return Objects.equals(HttpStatus.SUCCESS, this.get(CODE_TAG));
    }

    public boolean isWarn() {
        return Objects.equals(HttpStatus.WARN, this.get(CODE_TAG));
    }

    public boolean isError() {
        return Objects.equals(HttpStatus.ERROR, this.get(CODE_TAG));
    }

    @Override
    public AjaxResult put(String key, Object value) {
        super.put(key, value);
        return this;
    }
}
