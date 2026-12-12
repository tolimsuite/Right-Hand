package cn.tolim.righthand.infra.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.Permission;
import cn.tolim.righthand.domain.identity.Role;
import cn.tolim.righthand.domain.identity.RoleRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class JdbcRoleRepository implements RoleRepository {

    private static final String ROLE_COLUMNS = "role_id, code, name";

    private final JdbcClient jdbc;

    public JdbcRoleRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public List<Role> findAll() {
        return jdbc.sql("select " + ROLE_COLUMNS + " from roles order by code")
                .query((resultSet, rowNumber) -> new Role(
                        Id.of(resultSet.getString("role_id")),
                        resultSet.getString("code"),
                        resultSet.getString("name")))
                .list();
    }

    @Override
    public List<Permission> findAllPermissions() {
        return jdbc.sql("select permission_code, name from permissions order by permission_code")
                .query((resultSet, rowNumber) -> new Permission(
                        resultSet.getString("permission_code"),
                        resultSet.getString("name")))
                .list();
    }

    @Override
    public Optional<Role> findByCode(String code) {
        Validate.notBlank(code, "code");
        return jdbc.sql("select " + ROLE_COLUMNS + " from roles where code = :code")
                .param("code", code)
                .query((resultSet, rowNumber) -> new Role(
                        Id.of(resultSet.getString("role_id")),
                        resultSet.getString("code"),
                        resultSet.getString("name")))
                .optional();
    }

    @Override
    public Set<String> roleCodesOf(Id userId) {
        Validate.notNull(userId, "userId");
        return Set.copyOf(jdbc.sql("""
                        select r.code from user_roles ur
                        join roles r on r.role_id = ur.role_id
                        where ur.user_id = :userId
                        order by r.code
                        """)
                .param("userId", UUID.fromString(userId.value()))
                .query(String.class)
                .list());
    }

    @Override
    public Set<String> permissionCodesOf(Id userId) {
        Validate.notNull(userId, "userId");
        return Set.copyOf(jdbc.sql("""
                        select distinct rp.permission_code from user_roles ur
                        join role_permissions rp on rp.role_id = ur.role_id
                        where ur.user_id = :userId
                        order by rp.permission_code
                        """)
                .param("userId", UUID.fromString(userId.value()))
                .query(String.class)
                .list());
    }

    @Override
    public void assign(Id userId, Id roleId, Instant grantedAt) {
        Validate.notNull(userId, "userId");
        Validate.notNull(roleId, "roleId");
        Validate.notNull(grantedAt, "grantedAt");
        jdbc.sql("""
                        insert into user_roles (user_id, role_id, granted_at)
                        values (:userId, :roleId, :grantedAt)
                        on conflict (user_id, role_id) do nothing
                        """)
                .param("userId", UUID.fromString(userId.value()))
                .param("roleId", UUID.fromString(roleId.value()))
                .param("grantedAt", grantedAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public boolean unassign(Id userId, Id roleId) {
        Validate.notNull(userId, "userId");
        Validate.notNull(roleId, "roleId");
        return jdbc.sql("delete from user_roles where user_id = :userId and role_id = :roleId")
                .param("userId", UUID.fromString(userId.value()))
                .param("roleId", UUID.fromString(roleId.value()))
                .update() > 0;
    }
}
