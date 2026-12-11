package cn.tolim.righthand.domain.canvas;

import java.util.Locale;

public enum CanvasNodeCategory {

    TEXT,
    MEDIA,
    STRUCTURE,
    DATA;

    public String wireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
