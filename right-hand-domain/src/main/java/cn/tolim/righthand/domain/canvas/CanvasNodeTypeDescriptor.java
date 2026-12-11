package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record CanvasNodeTypeDescriptor(String name, String label, CanvasNodeCategory category,
                                       CanvasMediaKind mediaKind, boolean resizable, boolean connectable,
                                       double defaultWidth, double defaultHeight) {

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    public CanvasNodeTypeDescriptor {
        Validate.matches(name, "name", NAME_PATTERN);
        Validate.notBlank(label, "label");
        Validate.notNull(category, "category");
        Validate.isTrue(defaultWidth > 0, CommunalErrorCode.INVALID_ARGUMENT, "defaultWidth");
        Validate.isTrue(defaultHeight > 0, CommunalErrorCode.INVALID_ARGUMENT, "defaultHeight");
    }
}
