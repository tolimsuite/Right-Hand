package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record TextVector(String text, List<Double> values) {

    public TextVector {
        Validate.notBlank(text, "text");
        values = List.copyOf(Validate.notNull(values, "values"));
        Validate.isTrue(!values.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "values");
    }
}
