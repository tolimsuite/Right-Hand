package cn.tolim.righthand.communal.metrics;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public final class MetricNames {

    private static final String PREFIX = "right_hand";
    private static final Pattern SEGMENT = Pattern.compile("^[a-z][a-z0-9_]*$");

    private MetricNames() {
    }

    public static String counter(String domain, String name) {
        return base(domain, name) + "_total";
    }

    public static String gauge(String domain, String name) {
        return base(domain, name);
    }

    public static String histogram(String domain, String name, String unit) {
        Validate.matches(Validate.notNull(unit, "unit"), "unit", SEGMENT);
        return base(domain, name) + "_" + unit;
    }

    private static String base(String domain, String name) {
        Validate.matches(Validate.notNull(domain, "domain"), "domain", SEGMENT);
        Validate.matches(Validate.notNull(name, "name"), "name", SEGMENT);
        return PREFIX + "_" + domain + "_" + name;
    }
}
