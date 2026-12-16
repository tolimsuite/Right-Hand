package com.righthand.identity.domain;

import java.util.Set;

public record LocalPrincipal(
        long id,
        String issuer,
        String subject,
        String username,
        String email,
        Set<String> roles,
        Set<String> permissions) {
    public LocalPrincipal {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
