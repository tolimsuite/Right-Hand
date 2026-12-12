package cn.tolim.righthand.canvas.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

public final class SceneJsonDocument {

    public static final int MAX_JSON_LENGTH = 65_536;

    private SceneJsonDocument() {
    }

    public static Map<String, Object> requireWithinSize(Map<String, Object> document, ObjectMapper mapper,
                                                        String field) {
        Validate.notNull(document, field);
        Validate.notNull(mapper, "mapper");
        String json;
        try {
            json = mapper.writeValueAsString(document);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
        Validate.isTrue(json.length() <= MAX_JSON_LENGTH, CommunalErrorCode.INVALID_ARGUMENT, field);
        return document;
    }
}
