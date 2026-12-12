package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.Set;

public record LocalIdentity(User user, Set<String> roleCodes, Set<String> permissionCodes) {

    public LocalIdentity {
        Validate.notNull(user, "user");
        roleCodes = Set.copyOf(Validate.notNull(roleCodes, "roleCodes"));
        permissionCodes = Set.copyOf(Validate.notNull(permissionCodes, "permissionCodes"));
    }
}
