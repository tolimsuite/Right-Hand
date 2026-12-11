package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public record CanvasEdge(Id id, Id sourceNodeId, Id targetNodeId, String type,
                         Map<String, Object> data) {

    private static final Pattern TYPE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    public CanvasEdge {
        Validate.notNull(id, "id");
        Validate.notNull(sourceNodeId, "sourceNodeId");
        Validate.notNull(targetNodeId, "targetNodeId");
        Validate.matches(type, "type", TYPE_PATTERN);
        data = data == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }
}
