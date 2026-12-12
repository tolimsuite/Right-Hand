package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class LocalIdentityService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final Set<String> bootstrapAdminSubjects;

    public LocalIdentityService(UserRepository users, RoleRepository roles) {
        this(users, roles, Set.of());
    }

    public LocalIdentityService(UserRepository users, RoleRepository roles,
                                Collection<String> bootstrapAdminSubjects) {
        this.users = Validate.notNull(users, "users");
        this.roles = Validate.notNull(roles, "roles");
        this.bootstrapAdminSubjects = Set.copyOf(Validate.notNull(bootstrapAdminSubjects,
                "bootstrapAdminSubjects"));
    }

    public LocalIdentity signIn(String brainIdSubject, String name, String email, Instant signedInAt) {
        Validate.notBlank(brainIdSubject, "brainIdSubject");
        Validate.notNull(signedInAt, "signedInAt");
        User user = users.findByBrainIdSubject(brainIdSubject)
                .orElseGet(() -> provision(brainIdSubject, name, email, signedInAt));
        if (user.status() == UserStatus.DISABLED) {
            throw new BizException(CommunalErrorCode.FORBIDDEN, brainIdSubject);
        }
        return identityOf(refreshProfile(user, name, email, signedInAt));
    }

    public Optional<LocalIdentity> describe(String brainIdSubject) {
        Validate.notBlank(brainIdSubject, "brainIdSubject");
        return users.findByBrainIdSubject(brainIdSubject).map(this::identityOf);
    }

    private User provision(String brainIdSubject, String name, String email, Instant registeredAt) {
        User registered = User.register(brainIdSubject, name, email, registeredAt);
        if (!users.insertIfAbsent(registered)) {
            return users.findByBrainIdSubject(brainIdSubject).orElseThrow(
                    () -> new IllegalStateException("user missing after conflicting insert: " + brainIdSubject));
        }
        roles.findByCode(initialRoleCode(brainIdSubject))
                .ifPresent(role -> roles.assign(registered.userId(), role.roleId(), registeredAt));
        return registered;
    }

    private String initialRoleCode(String brainIdSubject) {
        return bootstrapAdminSubjects.contains(brainIdSubject) ? RoleCodes.ADMIN : RoleCodes.USER;
    }

    private User refreshProfile(User user, String name, String email, Instant changedAt) {
        User refreshed = user.withProfile(name, email, changedAt);
        if (refreshed.name().equals(user.name()) && Objects.equals(refreshed.email(), user.email())) {
            return user;
        }
        users.updateProfile(user.userId(), refreshed.name(), refreshed.email(), changedAt);
        return refreshed;
    }

    private LocalIdentity identityOf(User user) {
        return new LocalIdentity(user, roles.roleCodesOf(user.userId()), roles.permissionCodesOf(user.userId()));
    }
}
