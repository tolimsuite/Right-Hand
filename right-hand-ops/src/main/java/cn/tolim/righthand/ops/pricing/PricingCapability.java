package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.dictionary.CodedEnum;
import cn.tolim.righthand.communal.dictionary.Dictionaries;

public enum PricingCapability implements CodedEnum {

    IMAGE("image"),
    VIDEO("video"),
    LLM("llm");

    private final String code;

    PricingCapability(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    public static PricingCapability fromCode(String code) {
        return Dictionaries.requireCode(PricingCapability.class, code);
    }
}
