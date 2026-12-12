package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RoleRepository {

    List<Role> findAll();

    List<Permission> findAllPermissions();

    Optional<Role> findByCode(String code);

    Set<String> roleCodesOf(Id userId);

    Set<String> permissionCodesOf(Id userId);

    void assign(Id userId, Id roleId, Instant grantedAt);

    boolean unassign(Id userId, Id roleId);
}
