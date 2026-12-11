package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum SortOrder {

    ASC("asc"),
    DESC("desc");

    private final String code;

    SortOrder(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static SortOrder fromCode(String code) {
        for (SortOrder order : values()) {
            if (order.code.equals(code)) {
                return order;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, code);
    }
}
