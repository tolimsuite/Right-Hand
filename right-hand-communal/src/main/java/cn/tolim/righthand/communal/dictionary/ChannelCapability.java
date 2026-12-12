package cn.tolim.righthand.communal.dictionary;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum ChannelCapability implements CodedEnum {

    LLM("llm"),
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    EMBEDDING("embedding");

    private final String code;

    ChannelCapability(String code) {
        this.code = code;
    }

    @JsonValue
    @Override
    public String code() {
        return code;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ChannelCapability fromCode(String code) {
        return Dictionaries.requireCode(ChannelCapability.class, code);
    }
}
