package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Test
    void registerCreatesAnActiveUserWithTheProviderName() {
        User user = User.register("sub-1", " Alice ", " alice@example.com ", NOW);

        assertEquals("sub-1", user.brainIdSubject());
        assertEquals("Alice", user.name());
        assertEquals("alice@example.com", user.email());
        assertEquals(UserStatus.ACTIVE, user.status());
        assertEquals(NOW, user.createdAt());
        assertEquals(NOW, user.updatedAt());
        assertEquals(Id.of(user.userId().value()), user.userId());
    }

    @Test
    void registerFallsBackToEmailThenSubjectWhenTheNameIsMissing() {
        assertEquals("alice@example.com", User.register("sub-1", null, "alice@example.com", NOW).name());
        assertEquals("sub-1", User.register("sub-1", " ", null, NOW).name());
    }

    @Test
    void registerTreatsABlankEmailAsAbsent() {
        assertNull(User.register("sub-1", "Alice", "  ", NOW).email());
        assertNull(User.register("sub-1", "Alice", null, NOW).email());
    }

    @Test
    void registerRejectsABlankSubject() {
        BizException exception = assertThrows(BizException.class, () -> User.register(" ", "Alice", null, NOW));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void constructorRejectsABlankName() {
        BizException exception = assertThrows(BizException.class,
                () -> new User(Id.generate(), "sub-1", " ", null, UserStatus.ACTIVE, NOW, NOW));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void withProfileReplacesTheDisplayNameAndKeepsTheRegistrationData() {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);

        User updated = user.withProfile("Alice Cooper", "alice.cooper@example.com", NOW.plusSeconds(60));

        assertEquals(user.userId(), updated.userId());
        assertEquals("sub-1", updated.brainIdSubject());
        assertEquals("Alice Cooper", updated.name());
        assertEquals("alice.cooper@example.com", updated.email());
        assertEquals(NOW, updated.createdAt());
        assertEquals(NOW.plusSeconds(60), updated.updatedAt());
    }

    @Test
    void withStatusKeepsTheProfileAndChangesTheStatus() {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);

        User disabled = user.withStatus(UserStatus.DISABLED, NOW.plusSeconds(60));

        assertEquals("Alice", disabled.name());
        assertEquals(UserStatus.DISABLED, disabled.status());
        assertEquals(NOW.plusSeconds(60), disabled.updatedAt());
    }
}
