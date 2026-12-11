package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.UUID;
import java.util.regex.Pattern;

public record Id(String value) {

    private static final Pattern CANONICAL_UUID = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    public Id {
        Validate.matches(value, "id", CANONICAL_UUID);
        value = UUID.fromString(value).toString();
    }

    public static Id generate() {
        return new Id(UUID.randomUUID().toString());
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Id of(String value) {
        return new Id(value);
    }

    @JsonValue
    public String wire() {
        return value;
    }
}
