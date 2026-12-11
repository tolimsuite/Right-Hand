package cn.tolim.righthand.communal.error;

public enum ErrorCodeDomain {

    COMMUNAL("COMMUNAL", 1000, 1999, "i18n.messages"),
    CANVAS("CANVAS", 2000, 2999, "i18n.canvas.messages"),
    TASK("TASK", 3000, 3999, "i18n.task.messages"),
    PLUGIN("PLUGIN", 4000, 4999, "i18n.plugin.messages"),
    AGENT("AGENT", 5000, 5999, "i18n.agent.messages"),
    OPS("OPS", 6000, 6999, "i18n.ops.messages"),
    AUTH("AUTH", 7000, 7999, "i18n.auth.messages");

    private final String prefix;
    private final int minNumber;
    private final int maxNumber;
    private final String bundleName;

    ErrorCodeDomain(String prefix, int minNumber, int maxNumber, String bundleName) {
        this.prefix = prefix;
        this.minNumber = minNumber;
        this.maxNumber = maxNumber;
        this.bundleName = bundleName;
    }

    public String prefix() {
        return prefix;
    }

    public int minNumber() {
        return minNumber;
    }

    public int maxNumber() {
        return maxNumber;
    }

    public String bundleName() {
        return bundleName;
    }

    public boolean contains(int number) {
        return number >= minNumber && number <= maxNumber;
    }
}
