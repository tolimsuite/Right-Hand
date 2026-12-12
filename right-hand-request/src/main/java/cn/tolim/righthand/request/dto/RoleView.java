package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.identity.Role;

public record RoleView(String code, String name) {

    public static RoleView of(Role role) {
        return new RoleView(role.code(), role.name());
    }
}
