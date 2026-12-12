package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.domain.identity.Permission;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.identity.Role;
import cn.tolim.righthand.domain.identity.RoleCodes;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoleControllerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new RoleController(new IdentityAdministrationService(users, roles,
                    Clock.fixed(Instant.parse("2026-12-12T00:00:00Z"), ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listsTheSeededRoles() throws Exception {
        when(roles.findAll()).thenReturn(List.of(
                new Role(Id.generate(), RoleCodes.ADMIN, "Administrator"),
                new Role(Id.generate(), RoleCodes.USER, "User")));

        mockMvc.perform(get(ApiRoutes.ROLES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value(RoleCodes.ADMIN))
                .andExpect(jsonPath("$.items[0].name").value("Administrator"))
                .andExpect(jsonPath("$.items[1].code").value(RoleCodes.USER));
    }

    @Test
    void listsTheSeededPermissions() throws Exception {
        when(roles.findAllPermissions()).thenReturn(List.of(
                new Permission(PermissionCodes.MGT_ACCESS, "Management API access"),
                new Permission(PermissionCodes.BILLING_ADMIN, "Manage billing limits and credits")));

        mockMvc.perform(get(ApiRoutes.PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value(PermissionCodes.MGT_ACCESS))
                .andExpect(jsonPath("$.items[1].code").value(PermissionCodes.BILLING_ADMIN));
    }
}
