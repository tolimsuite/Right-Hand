package cn.tolim.righthand.infra.identity;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdentityConfigurationTest {

    @Test
    void parsesCommaSeparatedBootstrapAdminSubjects() {
        assertEquals(Set.of("sub-a", "sub-b"),
                IdentityConfiguration.bootstrapAdminSubjects(" sub-a , sub-b , "));
    }

    @Test
    void ignoresBlankBootstrapAdminConfiguration() {
        assertEquals(Set.of(), IdentityConfiguration.bootstrapAdminSubjects(null));
        assertEquals(Set.of(), IdentityConfiguration.bootstrapAdminSubjects(" "));
    }
}
