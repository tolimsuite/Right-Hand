package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record User(Id userId, String brainIdSubject, String name, String email, UserStatus status,
                   Instant createdAt, Instant updatedAt) {

    public User {
        Validate.notNull(userId, "userId");
        Validate.notBlank(brainIdSubject, "brainIdSubject");
        Validate.notBlank(name, "name");
        email = normalizedEmail(email);
        Validate.notNull(status, "status");
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
    }

    public static User register(String brainIdSubject, String name, String email, Instant registeredAt) {
        Validate.notBlank(brainIdSubject, "brainIdSubject");
        Validate.notNull(registeredAt, "registeredAt");
        return new User(Id.generate(), brainIdSubject, displayName(name, email, brainIdSubject), email,
                UserStatus.ACTIVE, registeredAt, registeredAt);
    }

    public User withProfile(String name, String email, Instant changedAt) {
        return new User(userId, brainIdSubject, displayName(name, email, brainIdSubject), email, status,
                createdAt, changedAt);
    }

    public User withStatus(UserStatus status, Instant changedAt) {
        return new User(userId, brainIdSubject, name, email, status, createdAt, changedAt);
    }

    public static String displayName(String name, String email, String brainIdSubject) {
        if (name != null && !name.isBlank()) {
            return name.strip();
        }
        if (email != null && !email.isBlank()) {
            return email.strip();
        }
        return brainIdSubject;
    }

    private static String normalizedEmail(String email) {
        return email == null || email.isBlank() ? null : email.strip();
    }
}
