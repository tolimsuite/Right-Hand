package cn.tolim.righthand.mgt;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.SessionRevocation;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.ops.JdbcBillingService;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.AuditTrailFilter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "right-hand.worker.enabled=false",
        "spring.session.data.redis.repository-type=default"})
class MgtSecurityTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private RoleRepository roleRepository;

    @MockitoBean
    private ChannelSettingsRepository channelSettingsRepository;

    @MockitoBean
    private ChannelConfigurationRepository channelConfigurationRepository;

    @MockitoBean
    private JdbcBillingService billingService;

    @MockitoBean
    private AuditRepository auditRepository;

    @MockitoBean
    private SessionRevocation sessionRevocation;

    @DynamicPropertySource
    static void fakeFfmpeg(DynamicPropertyRegistry registry) throws IOException {
        Path fake = Files.createTempFile("ffmpeg", ".sh");
        Files.writeString(fake, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8);
        assertTrue(fake.toFile().setExecutable(true));
        registry.add("right-hand.media.ffmpeg-path", fake::toString);
    }

    @Test
    void anonymousApiRequestsReceiveAJsonUnauthorizedEnvelope() throws Exception {
        mockMvc().perform(get(ApiRoutes.ROLES))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void actuatorInfoStaysPublic() throws Exception {
        mockMvc().perform(get("/actuator/info"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "alice")
    void authenticatedUsersWithoutTheManagementPermissionAreForbidden() throws Exception {
        mockMvc().perform(get(ApiRoutes.ROLES))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantIdentityReads() throws Exception {
        mockMvc().perform(get(ApiRoutes.ROLES))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.read"})
    void identityReadersListRoles() throws Exception {
        when(roleRepository.findAll()).thenReturn(List.of());

        mockMvc().perform(get(ApiRoutes.ROLES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.read"})
    void identityReadersPageUsers() throws Exception {
        when(userRepository.page(any())).thenAnswer(invocation ->
                PageResponse.of(List.of(), 0, invocation.getArgument(0, PageRequest.class)));

        mockMvc().perform(get(ApiRoutes.USERS).param("page", "0").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.size").value(5));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "identity.admin")
    void identityAdministrationWithoutManagementAccessIsForbidden() throws Exception {
        mockMvc().perform(patch(ApiRoutes.USERS + "/{userId}/status", Id.generate().value())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.read"})
    void identityReadersCannotChangeStatus() throws Exception {
        mockMvc().perform(patch(ApiRoutes.USERS + "/{userId}/status", Id.generate().value())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.admin"})
    void identityAdministratorsChangeStatus() throws Exception {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);
        when(userRepository.findById(user.userId())).thenReturn(Optional.of(user));
        when(roleRepository.roleCodesOf(user.userId())).thenReturn(Set.of("USER"));

        mockMvc().perform(patch(ApiRoutes.USERS + "/{userId}/status", user.userId().value())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(user.userId().value()))
                .andExpect(jsonPath("$.status").value("DISABLED"))
                .andExpect(jsonPath("$.roles[0]").value("USER"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantBillingAdministration() throws Exception {
        mockMvc().perform(put(ApiRoutes.BILLING + "/limits")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"MONTHLY\",\"amount\":\"100.00\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "billing.admin")
    void billingAdministrationWithoutManagementAccessIsForbidden() throws Exception {
        mockMvc().perform(post(ApiRoutes.BILLING + "/allocations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"100.00\",\"currency\":\"CNY\",\"reason\":\"quota\","
                                + "\"reference\":\"alloc-1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "billing.admin"})
    void billingAdministratorsAllocateQuotaAndChangeLimits() throws Exception {
        when(billingService.upsertLimit(eq(BillingPeriod.MONTHLY), any(BigDecimal.class), eq("alice")))
                .thenReturn(List.of());
        when(billingService.balance()).thenReturn(Money.of("100.00", "CNY"));

        mockMvc().perform(put(ApiRoutes.BILLING + "/limits")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"MONTHLY\",\"amount\":\"100.00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(0));

        mockMvc().perform(post(ApiRoutes.BILLING + "/allocations")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"100.00\",\"currency\":\"CNY\",\"reason\":\"quota\","
                                + "\"reference\":\"alloc-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("100.00"));

        verify(billingService).allocate(eq("alloc-1"), eq(Money.of("100.00", "CNY")), eq("quota"), eq("alice"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantAuditReads() throws Exception {
        mockMvc().perform(get(ApiRoutes.V1 + "/audit"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "audit.read"})
    void auditReadersQueryTheAuditTrail() throws Exception {
        when(auditRepository.findByTimeRange(any(), anyInt())).thenReturn(List.of());

        mockMvc().perform(get(ApiRoutes.V1 + "/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantChannelAdministration() throws Exception {
        mockMvc().perform(get(ApiRoutes.CHANNELS))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "channel.admin"})
    void channelAdministratorsListChannels() throws Exception {
        mockMvc().perform(get(ApiRoutes.CHANNELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels.length()").value(0));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantPluginAdministration() throws Exception {
        mockMvc().perform(get(ApiRoutes.PLUGINS))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void managementAccessAloneDoesNotGrantProtocolAdministration() throws Exception {
        mockMvc().perform(get(ApiRoutes.PROTOCOLS))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = "mgt.access")
    void stateChangingRequestsWithoutTheCsrfTokenAreForbidden() throws Exception {
        mockMvc().perform(post(ApiRoutes.SESSION_LOGOUT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.admin"})
    void managementMutationsAreAuditedWithTheActorPathMethodAndStatus() throws Exception {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);
        when(userRepository.findById(user.userId())).thenReturn(Optional.of(user));
        when(roleRepository.roleCodesOf(user.userId())).thenReturn(Set.of("USER"));

        mockMvc().perform(patch(ApiRoutes.USERS + "/{userId}/status", user.userId().value())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditRepository).append(event.capture());
        assertEquals(AuditTrailFilter.CHANGE_EVENT_CODE, event.getValue().code());
        assertEquals("alice", event.getValue().actorId());
        assertEquals("PATCH", event.getValue().details().get("method"));
        assertEquals(ApiRoutes.USERS + "/" + user.userId().value() + "/status",
                event.getValue().details().get("path"));
        assertEquals(200, event.getValue().details().get("status"));
    }

    @Test
    @WithMockUser(username = "alice", authorities = {"mgt.access", "identity.admin"})
    void disablingAUserRevokesTheSubjectsSessions() throws Exception {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);
        when(userRepository.findById(user.userId())).thenReturn(Optional.of(user));
        when(roleRepository.roleCodesOf(user.userId())).thenReturn(Set.of("USER"));

        mockMvc().perform(patch(ApiRoutes.USERS + "/{userId}/status", user.userId().value())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());

        verify(sessionRevocation).revokeAll("sub-1");
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void logoutClearsTheLocalSession() throws Exception {
        mockMvc().perform(post(ApiRoutes.SESSION_LOGOUT).with(csrf()))
                .andExpect(status().isNoContent());
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
