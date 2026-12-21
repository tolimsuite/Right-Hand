package cn.tolim.righthand.support.result;

import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.util.UserFacingErrorMessage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Objects;

public class AjaxResult extends HashMap<String, Object> {
    private static final long serialVersionUID = 1L;

    public static final String CODE_TAG = "code";

    public static final String MSG_TAG = "msg";

    public static final String DATA_TAG = "data";

    private static final String DEFAULT_SUCCESS_MESSAGE_KEY = "operation.success";
    private static final String DEFAULT_ERROR_MESSAGE_KEY = "operation.failed";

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

    private static final String PROVIDER_QUOTA_MESSAGE_KEY = "error.support.ajax_result.provider_quota";
    private static final String PROVIDER_UNAVAILABLE_MESSAGE_KEY = "error.support.ajax_result.provider_unavailable";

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
        return AjaxResult.success(Messages.get(DEFAULT_SUCCESS_MESSAGE_KEY));
    }

    public static AjaxResult success(Object data) {
        return AjaxResult.success(Messages.get(DEFAULT_SUCCESS_MESSAGE_KEY), data);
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
        return AjaxResult.error(Messages.get(DEFAULT_ERROR_MESSAGE_KEY));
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
            return UserFacingErrorMessage.localize(null, Messages.get(DEFAULT_ERROR_MESSAGE_KEY));
        }
        String lowerMessage = message.toLowerCase(Locale.ROOT);
        for (String token : PROVIDER_QUOTA_MESSAGE_TOKENS) {
            if (lowerMessage.contains(token)) {
                return Messages.get(PROVIDER_QUOTA_MESSAGE_KEY);
            }
        }
        for (String token : PROVIDER_INTERNAL_MESSAGE_TOKENS) {
            if (lowerMessage.contains(token)) {
                return Messages.get(PROVIDER_UNAVAILABLE_MESSAGE_KEY);
            }
        }
        return UserFacingErrorMessage.localize(message, Messages.get(DEFAULT_ERROR_MESSAGE_KEY));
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
