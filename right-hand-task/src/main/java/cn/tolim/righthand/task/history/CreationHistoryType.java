package cn.tolim.righthand.task.history;

public enum CreationHistoryType {

    TASK("task"),
    ASSET("asset");

    private final String code;

    CreationHistoryType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
