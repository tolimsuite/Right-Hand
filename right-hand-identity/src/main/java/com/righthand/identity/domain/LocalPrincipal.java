package com.righthand.identity.domain;

import java.util.Set;

public record LocalPrincipal(
        long id,
        String issuer,
        String subject,
        String username,
        String email,
        String userType,
        Set<String> roles,
        Set<String> permissions) {
    public LocalPrincipal {
        userType = userType == null || userType.isBlank() ? "user" : userType;
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    public LocalPrincipal(
            long id,
            String issuer,
            String subject,
            String username,
            String email,
            Set<String> roles,
            Set<String> permissions) {
        this(id, issuer, subject, username, email, "user", roles, permissions);
    }

    public boolean isMgt() {
        return "admin".equals(userType) || roles.contains("MGT");
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
