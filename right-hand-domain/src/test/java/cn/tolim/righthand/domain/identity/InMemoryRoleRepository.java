package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class InMemoryRoleRepository implements RoleRepository {

    private final List<Role> roles;
    private final List<Permission> permissions;
    private final Map<String, Set<String>> rolePermissions = new HashMap<>();
    private final Map<Id, Set<Id>> assignments = new HashMap<>();

    InMemoryRoleRepository(List<Role> roles, List<Permission> permissions) {
        this.roles = List.copyOf(roles);
        this.permissions = List.copyOf(permissions);
    }

    void grant(String roleCode, String... permissionCodes) {
        rolePermissions.put(roleCode, Set.of(permissionCodes));
    }

    @Override
    public List<Role> findAll() {
        return roles;
    }

    @Override
    public List<Permission> findAllPermissions() {
        return permissions;
    }

    @Override
    public Optional<Role> findByCode(String code) {
        return roles.stream().filter(role -> role.code().equals(code)).findFirst();
    }

    @Override
    public Set<String> roleCodesOf(Id userId) {
        Set<Id> roleIds = assignments.getOrDefault(userId, Set.of());
        return roles.stream().filter(role -> roleIds.contains(role.roleId()))
                .map(Role::code)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public Set<String> permissionCodesOf(Id userId) {
        Set<String> codes = new LinkedHashSet<>();
        for (String roleCode : roleCodesOf(userId)) {
            codes.addAll(rolePermissions.getOrDefault(roleCode, Set.of()));
        }
        return codes;
    }

    @Override
    public void assign(Id userId, Id roleId, Instant grantedAt) {
        assignments.computeIfAbsent(userId, key -> new HashSet<>()).add(roleId);
    }

    @Override
    public boolean unassign(Id userId, Id roleId) {
        Set<Id> roleIds = assignments.get(userId);
        return roleIds != null && roleIds.remove(roleId);
    }
}
