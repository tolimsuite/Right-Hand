package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IdentityValuesTest {

    @Test
    void rolesAndPermissionsRejectBlankCodes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new Role(Id.generate(), " ", "Administrator")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new Permission(" ", "Audit")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new Permission("audit.read", " ")).errorCode());
    }

    @Test
    void userSummaryCopiesTheRoleCodes() {
        User user = User.register("sub-1", "Alice", "alice@example.com", java.time.Instant.EPOCH);
        Set<String> roleCodes = new LinkedHashSet<>(Set.of("ADMIN"));

        UserSummary summary = new UserSummary(user, roleCodes);
        roleCodes.add("USER");

        assertEquals(user, summary.user());
        assertEquals(Set.of("ADMIN"), summary.roleCodes());
        assertThrows(UnsupportedOperationException.class, () -> summary.roleCodes().add("USER"));
    }

    @Test
    void localIdentityCopiesItsSetsAndRejectsMissingParts() {
        User user = User.register("sub-1", "Alice", "alice@example.com", java.time.Instant.EPOCH);
        Set<String> permissions = new LinkedHashSet<>(Set.of(PermissionCodes.MGT_ACCESS));

        LocalIdentity identity = new LocalIdentity(user, Set.of(RoleCodes.ADMIN), permissions);
        permissions.add(PermissionCodes.AUDIT_READ);

        assertEquals(Set.of(PermissionCodes.MGT_ACCESS), identity.permissionCodes());
        assertEquals(Set.of(RoleCodes.ADMIN), identity.roleCodes());
        assertThrows(UnsupportedOperationException.class, () -> identity.roleCodes().add(RoleCodes.USER));
    }

    @Test
    void permissionCodesMatchTheSeededContract() {
        assertEquals("mgt.access", PermissionCodes.MGT_ACCESS);
        assertEquals("identity.read", PermissionCodes.IDENTITY_READ);
        assertEquals("identity.admin", PermissionCodes.IDENTITY_ADMIN);
        assertEquals("audit.read", PermissionCodes.AUDIT_READ);
        assertEquals("approval.admin", PermissionCodes.APPROVAL_ADMIN);
        assertEquals("billing.admin", PermissionCodes.BILLING_ADMIN);
        assertEquals("channel.admin", PermissionCodes.CHANNEL_ADMIN);
        assertEquals("plugin.admin", PermissionCodes.PLUGIN_ADMIN);
        assertEquals("protocol.admin", PermissionCodes.PROTOCOL_ADMIN);
        assertEquals("ADMIN", RoleCodes.ADMIN);
        assertEquals("USER", RoleCodes.USER);
    }
}
