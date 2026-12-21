package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.alibaba.fastjson2.schema.JSONSchema;
import java.util.List;

public final class SkillMethodInputContract {
    private SkillMethodInputContract() {}

    public static JSONObject objectParameters(String schemaJson) {
        Object value;
        try {
            value = JSON.parse(schemaJson == null || schemaJson.isBlank() ? "{}" : schemaJson);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.1"));
        }
        if (!(value instanceof JSONObject schema))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.1"));
        return objectParameters(schema);
    }

    public static JSONObject objectParameters(JSONObject canonical) {
        if (canonical == null)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.1"));
        JSONObject effective = JSON.parseObject(
                SkillContractExamples.constraints(canonical).toJSONString(JSONWriter.Feature.WriteMapNullValue));
        if (effective.containsKey("type") && !"object".equals(effective.get("type")))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.2"));
        if (effective.containsKey("properties") && !(effective.get("properties") instanceof JSONObject))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.3"));
        if (effective.containsKey("required")
                && (!(effective.get("required") instanceof List<?> fields)
                        || fields.stream().anyMatch(field -> !(field instanceof String))))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.4"));
        effective.put("type", "object");
        effective.putIfAbsent("properties", new JSONObject());
        if ("NONE".equals(canonical.getString(SkillContractExamples.INPUT_MODE))
                || "FREE_FORM".equals(canonical.getString(SkillContractExamples.INPUT_MODE))) {
            effective.put("additionalProperties", false);
        }
        if (Boolean.FALSE.equals(effective.get("additionalProperties"))
                && effective.get("required") instanceof List<?> fields
                && fields.stream()
                        .anyMatch(
                                field -> !effective.getJSONObject("properties").containsKey(field)))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.5"));
        try {
            if (JSONSchema.of(effective) == null) throw new IllegalArgumentException();
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.skill.service.skill_method_input_contract.6"), invalid);
        }
        return effective;
    }
}
