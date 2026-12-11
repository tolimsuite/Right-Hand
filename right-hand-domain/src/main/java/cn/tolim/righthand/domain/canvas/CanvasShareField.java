package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum CanvasShareField {

    TITLE("title"),
    VIEWPORT("viewport"),
    NODES("nodes"),
    EDGES("edges");

    private final String wireValue;

    CanvasShareField(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static Set<CanvasShareField> all() {
        return Collections.unmodifiableSet(EnumSet.allOf(CanvasShareField.class));
    }

    public static CanvasShareField fromWire(String wireValue) {
        for (CanvasShareField field : values()) {
            if (field.wireValue.equals(wireValue)) {
                return field;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
