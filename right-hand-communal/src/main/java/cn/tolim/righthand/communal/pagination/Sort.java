package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record Sort(String field, SortOrder order) {

    private static final Pattern FIELD_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    public Sort {
        Validate.matches(Validate.notNull(field, "field"), "field", FIELD_PATTERN);
        Validate.notNull(order, "order");
    }

    public static Sort of(String field) {
        return new Sort(field, SortOrder.ASC);
    }

    public static Sort of(String field, SortOrder order) {
        return new Sort(field, order);
    }
}
