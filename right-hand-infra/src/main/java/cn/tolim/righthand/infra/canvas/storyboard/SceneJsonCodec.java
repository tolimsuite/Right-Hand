package cn.tolim.righthand.infra.canvas.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

public final class SceneJsonCodec {

    private static final TypeReference<Map<String, Object>> DOCUMENT = new TypeReference<>() {
    };

    private final ObjectMapper mapper;

    public SceneJsonCodec(ObjectMapper mapper) {
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    public String toJson(Map<String, Object> document) {
        Validate.notNull(document, "document");
        try {
            return mapper.writeValueAsString(document);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    public Map<String, Object> fromJson(String json) {
        Validate.notNull(json, "json");
        try {
            return mapper.readValue(json, DOCUMENT);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
