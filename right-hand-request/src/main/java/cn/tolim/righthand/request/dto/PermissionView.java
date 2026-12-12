package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.identity.Permission;

public record PermissionView(String code, String name) {

    public static PermissionView of(Permission permission) {
        return new PermissionView(permission.code(), permission.name());
    }
}
