package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public record CanvasNode(Id id, String type, double x, double y, double width, double height,
                         Map<String, Object> data) {

    private static final Pattern TYPE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    public CanvasNode {
        Validate.notNull(id, "id");
        Validate.matches(type, "type", TYPE_PATTERN);
        Validate.isTrue(width >= 0, CommunalErrorCode.INVALID_ARGUMENT, "width");
        Validate.isTrue(height >= 0, CommunalErrorCode.INVALID_ARGUMENT, "height");
        data = data == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }
}
