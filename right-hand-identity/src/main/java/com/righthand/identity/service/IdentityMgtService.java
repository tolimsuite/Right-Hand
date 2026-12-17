package com.righthand.identity.service;

import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class IdentityMgtService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> USER_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> PROTECTED_ROLES = Set.of("USER", "MGT");

    private final JdbcTemplate jdbcTemplate;

    public IdentityMgtService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResult<UserView> listUsers(String query, String status, int page, int size) {
        validatePage(page, size);
        StringBuilder where = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query)) {
            String term = query.trim().toLowerCase(Locale.ROOT);
            where.append(" and (lower(coalesce(username, '')) like ? or lower(coalesce(email, '')) like ? or lower(subject) like ?)");
            args.add("%" + term + "%");
            args.add("%" + term + "%");
            args.add("%" + term + "%");
        }
        if (StringUtils.hasText(status)) {
            String normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!USER_STATUSES.contains(normalizedStatus)) {
                throw new ValidationException("INVALID_USER_STATUS", "User status must be ACTIVE or DISABLED.");
            }
            where.append(" and status = ?");
            args.add(normalizedStatus);
        }
        Long total = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<UserRow> rows = jdbcTemplate.query(
                "select id, username, email, status, issuer, subject, created_at, user_type from rh_identity_user"
                        + where + " order by id desc limit ? offset ?",
                (rs, rowNum) -> mapRow(rs), pageArgs.toArray());
        List<UserView> items = rows.stream().map(this::toView).toList();
        return new PageResult<>(items, page, size, total == null ? 0L : total);
    }

    @Transactional(readOnly = true)
    public UserView getUser(long userId) {
        UserRow row = findUser(userId);
        return toView(row);
    }

    @Transactional
    public UserView updateUserStatus(long userId, String status) {
        String normalizedStatus = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!USER_STATUSES.contains(normalizedStatus)) {
            throw new ValidationException("INVALID_USER_STATUS", "User status must be ACTIVE or DISABLED.");
        }
        int updated = jdbcTemplate.update(
                "update rh_identity_user set status = ?, updated_at = CURRENT_TIMESTAMP where id = ?",
                normalizedStatus, userId);
        if (updated == 0) {
            throw new NotFoundException("IDENTITY_USER_NOT_FOUND", "User was not found.");
        }
        return getUser(userId);
    }

    @Transactional
    public UserView replaceUserRoles(long userId, List<String> roleCodes) {
        findUser(userId);
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw new ValidationException("INVALID_USER_ROLES", "At least one role code is required.");
        }
        LinkedHashSet<String> normalizedCodes = new LinkedHashSet<>();
        for (String roleCode : roleCodes) {
            if (!StringUtils.hasText(roleCode)) {
                throw new ValidationException("INVALID_USER_ROLES", "Role code must not be blank.");
            }
            normalizedCodes.add(roleCode.trim().toUpperCase(Locale.ROOT));
        }
        List<Long> roleIds = new ArrayList<>();
        for (String code : normalizedCodes) {
            Long roleId = jdbcTemplate.query("select id from rh_identity_role where code = ?",
                    rs -> rs.next() ? rs.getLong(1) : null, code);
            if (roleId == null) {
                throw new ValidationException("INVALID_USER_ROLES", "Role does not exist: " + code);
            }
            roleIds.add(roleId);
        }
        jdbcTemplate.update("delete from rh_identity_user_role where user_id = ?", userId);
        for (Long roleId : roleIds) {
            jdbcTemplate.update("insert into rh_identity_user_role (user_id, role_id) values (?, ?)", userId, roleId);
        }
        return getUser(userId);
    }

    @Transactional(readOnly = true)
    public List<RoleView> listRoles() {
        return jdbcTemplate.query(
                "select id, code, name from rh_identity_role order by id",
                (rs, rowNum) -> new RoleRow(rs.getLong("id"), rs.getString("code"), rs.getString("name")))
                .stream().map(this::toRoleView).toList();
    }

    @Transactional
    public RoleView createRole(String code, String name) {
        String normalizedCode = normalizeRoleCode(code);
        if (roleExists(normalizedCode)) {
            throw new ConflictException("IDENTITY_ROLE_EXISTS", "Role code already exists.");
        }
        String normalizedName = validateRoleName(name);
        Long nextId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) + 1 from rh_identity_role", Long.class);
        if (nextId == null) {
            throw new IllegalStateException("Could not allocate a role id");
        }
        jdbcTemplate.update("insert into rh_identity_role (id, code, name) values (?, ?, ?)",
                nextId, normalizedCode, normalizedName);
        return findRoleById(nextId);
    }

    @Transactional
    public RoleView updateRole(long roleId, String name) {
        requireRole(roleId);
        String normalizedName = validateRoleName(name);
        jdbcTemplate.update("update rh_identity_role set name = ? where id = ?", normalizedName, roleId);
        return findRoleById(roleId);
    }

    @Transactional
    public void deleteRole(long roleId) {
        RoleRow role = requireRoleRow(roleId);
        if (PROTECTED_ROLES.contains(role.code())) {
            throw new ConflictException("IDENTITY_ROLE_PROTECTED", "Built-in roles cannot be deleted.");
        }
        Long userCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user_role where role_id = ?", Long.class, roleId);
        if (userCount != null && userCount > 0) {
            throw new ConflictException("IDENTITY_ROLE_IN_USE", "Role is still assigned to users.");
        }
        jdbcTemplate.update("delete from rh_identity_role_permission where role_id = ?", roleId);
        jdbcTemplate.update("delete from rh_identity_role where id = ?", roleId);
    }

    @Transactional(readOnly = true)
    public List<PermissionView> listPermissions() {
        return jdbcTemplate.query(
                "select id, code, description from rh_identity_permission order by id",
                (rs, rowNum) -> new PermissionView(
                        rs.getLong("id"), rs.getString("code"), rs.getString("description")));
    }

    @Transactional
    public RoleView replaceRolePermissions(long roleId, List<String> permissionCodes) {
        requireRole(roleId);
        LinkedHashSet<String> normalizedCodes = new LinkedHashSet<>();
        if (permissionCodes != null) {
            for (String code : permissionCodes) {
                if (!StringUtils.hasText(code)) {
                    throw new ValidationException("INVALID_ROLE_PERMISSIONS", "Permission code must not be blank.");
                }
                normalizedCodes.add(code.trim());
            }
        }
        List<Long> permissionIds = new ArrayList<>();
        for (String code : normalizedCodes) {
            Long permissionId = jdbcTemplate.query("select id from rh_identity_permission where code = ?",
                    rs -> rs.next() ? rs.getLong(1) : null, code);
            if (permissionId == null) {
                throw new ValidationException("INVALID_ROLE_PERMISSIONS", "Permission does not exist: " + code);
            }
            permissionIds.add(permissionId);
        }
        jdbcTemplate.update("delete from rh_identity_role_permission where role_id = ?", roleId);
        for (Long permissionId : permissionIds) {
            jdbcTemplate.update(
                    "insert into rh_identity_role_permission (role_id, permission_id) values (?, ?)",
                    roleId, permissionId);
        }
        return findRoleById(roleId);
    }

    private UserRow findUser(long userId) {
        List<UserRow> rows = jdbcTemplate.query(
                "select id, username, email, status, issuer, subject, created_at, user_type from rh_identity_user where id = ?",
                (rs, rowNum) -> mapRow(rs), userId);
        if (rows.isEmpty()) {
            throw new NotFoundException("IDENTITY_USER_NOT_FOUND", "User was not found.");
        }
        return rows.get(0);
    }

    private void requireRole(long roleId) {
        if (jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_role where id = ?", Long.class, roleId) == 0) {
            throw new NotFoundException("IDENTITY_ROLE_NOT_FOUND", "Role was not found.");
        }
    }

    private boolean roleExists(String code) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_role where code = ?", Long.class, code);
        return count != null && count > 0;
    }

    private RoleRow requireRoleRow(long roleId) {
        List<RoleRow> rows = jdbcTemplate.query("select id, code, name from rh_identity_role where id = ?",
                (rs, rowNum) -> new RoleRow(rs.getLong("id"), rs.getString("code"), rs.getString("name")),
                roleId);
        if (rows.isEmpty()) {
            throw new NotFoundException("IDENTITY_ROLE_NOT_FOUND", "Role was not found.");
        }
        return rows.get(0);
    }

    private RoleView findRoleById(long roleId) {
        return toRoleView(requireRoleRow(roleId));
    }

    private UserView toView(UserRow row) {
        return new UserView(row.id(), row.username(), row.email(), row.status(),
                row.issuer(), row.subject(), row.createdAt(), rolesForUser(row.id()), row.userType());
    }

    private List<String> rolesForUser(long userId) {
        return jdbcTemplate.queryForList(
                "select r.code from rh_identity_role r join rh_identity_user_role ur on ur.role_id = r.id "
                        + "where ur.user_id = ? order by r.id",
                String.class, userId);
    }

    private RoleView toRoleView(RoleRow row) {
        List<String> permissionCodes = jdbcTemplate.queryForList(
                "select p.code from rh_identity_permission p join rh_identity_role_permission rp "
                        + "on rp.permission_id = p.id where rp.role_id = ? order by p.id",
                String.class, row.id());
        Long userCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user_role where role_id = ?", Long.class, row.id());
        return new RoleView(row.id(), row.code(), row.name(), permissionCodes, userCount == null ? 0L : userCount);
    }

    private static UserRow mapRow(ResultSet rs) throws SQLException {
        return new UserRow(
                rs.getLong("id"), rs.getString("username"), rs.getString("email"), rs.getString("status"),
                rs.getString("issuer"), rs.getString("subject"), rs.getTimestamp("created_at").toInstant(),
                rs.getString("user_type"));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String normalizeRoleCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new ValidationException("INVALID_ROLE_CODE", "Role code is required.");
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z][A-Z0-9_]{1,63}")) {
            throw new ValidationException("INVALID_ROLE_CODE", "Role code must match [A-Z][A-Z0-9_]{1,63}.");
        }
        return normalized;
    }

    private static String validateRoleName(String name) {
        if (!StringUtils.hasText(name) || name.trim().length() > 128) {
            throw new ValidationException("INVALID_ROLE_NAME", "Role name must be 1 to 128 characters.");
        }
        return name.trim();
    }

    private record UserRow(long id, String username, String email, String status, String issuer,
                           String subject, Instant createdAt, String userType) {
    }

    private record RoleRow(long id, String code, String name) {
    }

    public record UserView(long id, String username, String email, String status, String issuer,
                           String subject, Instant createdAt, List<String> roles, String userType) {
    }

    public record RoleView(long id, String code, String name, List<String> permissionCodes, long userCount) {
    }

    public record PermissionView(long id, String code, String description) {
    }
}
