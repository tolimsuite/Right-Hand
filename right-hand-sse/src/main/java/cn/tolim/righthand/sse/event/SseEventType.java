package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.dictionary.CodedEnum;
import cn.tolim.righthand.communal.dictionary.Dictionaries;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum SseEventType implements CodedEnum {

    TASK_SNAPSHOT("task.snapshot"),
    TASK_STATUS("task.status"),
    TASK_PROGRESS("task.progress"),
    TASK_DELTA("task.delta"),
    TASK_RESULT("task.result"),
    TASK_ERROR("task.error");

    private final String code;

    SseEventType(String code) {
        this.code = code;
    }

    @JsonValue
    @Override
    public String code() {
        return code;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static SseEventType fromCode(String code) {
        return Dictionaries.requireCode(SseEventType.class, code);
    }
}
