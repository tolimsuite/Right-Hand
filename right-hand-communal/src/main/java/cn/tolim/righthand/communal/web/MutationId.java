package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public record MutationId(String value) {

    public MutationId {
        Validate.lengthBetween(value, "mutationId", 8, 128);
    }

    @JsonValue
    public String wire() {
        return value;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MutationId of(String value) {
        return new MutationId(value);
    }
}
