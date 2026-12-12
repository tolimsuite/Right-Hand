package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.domain.identity.Role;
import cn.tolim.righthand.domain.identity.RoleCodes;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserAdminControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Role ADMIN_ROLE = new Role(Id.generate(), RoleCodes.ADMIN, "Administrator");

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new UserAdminController(new IdentityAdministrationService(users, roles,
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listsAUserPageWithRoles() throws Exception {
        User alice = User.register("sub-1", "Alice", "alice@example.com", NOW);
        when(users.page(any())).thenReturn(PageResponse.of(List.of(alice), 1, PageRequest.of(0, 2)));
        when(roles.roleCodesOf(alice.userId())).thenReturn(Set.of(RoleCodes.USER));

        mockMvc.perform(get(ApiRoutes.USERS).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(alice.userId().value()))
                .andExpect(jsonPath("$.items[0].name").value("Alice"))
                .andExpect(jsonPath("$.items[0].email").value("alice@example.com"))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].roles[0]").value(RoleCodes.USER))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void rejectsANonNumericPageParameter() throws Exception {
        mockMvc.perform(get(ApiRoutes.USERS).param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void changesTheUserStatus() throws Exception {
        User alice = User.register("sub-1", "Alice", null, NOW);
        when(users.findById(alice.userId())).thenReturn(Optional.of(alice));
        when(roles.roleCodesOf(alice.userId())).thenReturn(Set.of(RoleCodes.USER));

        mockMvc.perform(patch(ApiRoutes.USERS + "/{userId}/status", alice.userId().value())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"))
                .andExpect(jsonPath("$.updatedAt").value(NOW.toString()));
    }

    @Test
    void rejectsAnUnknownUserStatusUpdate() throws Exception {
        Id unknown = Id.generate();
        when(users.findById(unknown)).thenReturn(Optional.empty());

        mockMvc.perform(patch(ApiRoutes.USERS + "/{userId}/status", unknown.value())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void rejectsAnUnknownStatusValue() throws Exception {
        mockMvc.perform(patch(ApiRoutes.USERS + "/{userId}/status", Id.generate().value())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELETED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void assignsARole() throws Exception {
        User alice = User.register("sub-1", "Alice", null, NOW);
        when(users.findById(alice.userId())).thenReturn(Optional.of(alice));
        when(roles.findByCode(RoleCodes.ADMIN)).thenReturn(Optional.of(ADMIN_ROLE));
        when(roles.roleCodesOf(alice.userId())).thenReturn(Set.of(RoleCodes.ADMIN));

        mockMvc.perform(put(ApiRoutes.USERS + "/{userId}/roles/{roleCode}", alice.userId().value(),
                        RoleCodes.ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value(RoleCodes.ADMIN));
    }

    @Test
    void rejectsAnUnknownRole() throws Exception {
        User alice = User.register("sub-1", "Alice", null, NOW);
        when(users.findById(alice.userId())).thenReturn(Optional.of(alice));
        when(roles.findByCode("OWNER")).thenReturn(Optional.empty());

        mockMvc.perform(put(ApiRoutes.USERS + "/{userId}/roles/{roleCode}", alice.userId().value(), "OWNER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void revokesARoleWithNoContent() throws Exception {
        User alice = User.register("sub-1", "Alice", null, NOW);
        when(users.findById(alice.userId())).thenReturn(Optional.of(alice));
        when(roles.findByCode(RoleCodes.ADMIN)).thenReturn(Optional.of(ADMIN_ROLE));

        mockMvc.perform(delete(ApiRoutes.USERS + "/{userId}/roles/{roleCode}", alice.userId().value(),
                        RoleCodes.ADMIN))
                .andExpect(status().isNoContent());
    }
}
