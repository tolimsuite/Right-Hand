package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

public final class IdentityAdministrationService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final Clock clock;
    private final SessionRevocation sessionRevocation;

    public IdentityAdministrationService(UserRepository users, RoleRepository roles, Clock clock) {
        this(users, roles, clock, SessionRevocation.none());
    }

    public IdentityAdministrationService(UserRepository users, RoleRepository roles, Clock clock,
                                         SessionRevocation sessionRevocation) {
        this.users = Validate.notNull(users, "users");
        this.roles = Validate.notNull(roles, "roles");
        this.clock = Validate.notNull(clock, "clock");
        this.sessionRevocation = Validate.notNull(sessionRevocation, "sessionRevocation");
    }

    public PageResponse<UserSummary> pageUsers(PageRequest page) {
        PageResponse<User> found = users.page(page);
        return new PageResponse<>(found.items().stream().map(this::summarize).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    public UserSummary changeStatus(Id userId, UserStatus status) {
        Validate.notNull(status, "status");
        User user = requireUser(userId);
        if (user.status() == status) {
            return summarize(user);
        }
        Instant changedAt = clock.instant();
        users.updateStatus(userId, status, changedAt);
        if (status == UserStatus.DISABLED) {
            sessionRevocation.revokeAll(user.brainIdSubject());
        }
        return summarize(user.withStatus(status, changedAt));
    }

    public List<Role> listRoles() {
        return roles.findAll();
    }

    public List<Permission> listPermissions() {
        return roles.findAllPermissions();
    }

    public UserSummary assignRole(Id userId, String roleCode) {
        User user = requireUser(userId);
        Role role = requireRole(roleCode);
        roles.assign(userId, role.roleId(), clock.instant());
        return summarize(user);
    }

    public UserSummary revokeRole(Id userId, String roleCode) {
        User user = requireUser(userId);
        Role role = requireRole(roleCode);
        roles.unassign(userId, role.roleId());
        return summarize(user);
    }

    private User requireUser(Id userId) {
        Validate.notNull(userId, "userId");
        return users.findById(userId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, userId.value()));
    }

    private Role requireRole(String roleCode) {
        Validate.notBlank(roleCode, "roleCode");
        return roles.findByCode(roleCode)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, roleCode));
    }

    private UserSummary summarize(User user) {
        return new UserSummary(user, roles.roleCodesOf(user.userId()));
    }
}
