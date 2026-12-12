package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record Role(Id roleId, String code, String name) {

    public Role {
        Validate.notNull(roleId, "roleId");
        Validate.notBlank(code, "code");
        Validate.notBlank(name, "name");
    }
}
