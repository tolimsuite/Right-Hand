package cn.tolim.righthand.communal.dictionary;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum TaskStatus implements CodedEnum {

    PENDING("PENDING"),
    RUNNING("RUNNING"),
    RETRYING("RETRYING"),
    SUCCEEDED("SUCCEEDED"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED");

    private final String code;

    TaskStatus(String code) {
        this.code = code;
    }

    @JsonValue
    @Override
    public String code() {
        return code;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static TaskStatus fromCode(String code) {
        return Dictionaries.requireCode(TaskStatus.class, code);
    }
}
