package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record TaskFailure(String code, String message) {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    public TaskFailure {
        Validate.matches(code, "code", CODE_PATTERN);
        Validate.notBlank(message, "message");
    }
}
