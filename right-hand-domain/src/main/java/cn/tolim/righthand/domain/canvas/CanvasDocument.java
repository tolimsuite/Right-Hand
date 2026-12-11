package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.Map;

public record CanvasDocument(String title, Map<String, Object> viewport) {

    public static final int MAX_TITLE_LENGTH = 200;

    public CanvasDocument {
        if (title != null) {
            Validate.lengthBetween(title, "title", 1, MAX_TITLE_LENGTH);
        }
        viewport = Map.copyOf(Validate.notNull(viewport, "viewport"));
    }

    public static CanvasDocument empty() {
        return new CanvasDocument(null, Map.of("x", 0, "y", 0, "zoom", 1));
    }
}
