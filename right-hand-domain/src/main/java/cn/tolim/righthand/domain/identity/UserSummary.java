package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.Set;

public record UserSummary(User user, Set<String> roleCodes) {

    public UserSummary {
        Validate.notNull(user, "user");
        roleCodes = Set.copyOf(Validate.notNull(roleCodes, "roleCodes"));
    }
}
