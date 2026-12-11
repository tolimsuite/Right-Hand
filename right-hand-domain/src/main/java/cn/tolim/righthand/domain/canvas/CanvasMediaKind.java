package cn.tolim.righthand.domain.canvas;

import java.util.Locale;

public enum CanvasMediaKind {

    IMAGE,
    VIDEO,
    AUDIO;

    public String wireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
