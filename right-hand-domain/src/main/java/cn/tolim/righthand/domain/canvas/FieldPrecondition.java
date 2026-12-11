package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record FieldPrecondition(String path, Object expected) {

    private static final Pattern PATH_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_.\\[\\]-]*$");

    public FieldPrecondition {
        Validate.matches(path, "path", PATH_PATTERN);
    }
}
