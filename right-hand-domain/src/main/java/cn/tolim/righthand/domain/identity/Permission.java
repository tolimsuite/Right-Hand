package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.validation.Validate;

public record Permission(String code, String name) {

    public Permission {
        Validate.notBlank(code, "code");
        Validate.notBlank(name, "name");
    }
}
