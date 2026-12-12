package cn.tolim.righthand.portal;

import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import cn.tolim.righthand.request.web.ApiRoutes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "right-hand.worker.enabled=false"})
class PortalSecurityTest {

    private static final String UNKNOWN_ID = "11111111-1111-1111-1111-111111111111";
    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private ShareRepository shareRepository;

    @MockitoBean
    private AssetRepository assetRepository;

    @MockitoBean
    private ChannelSettingsRepository channelSettingsRepository;

    @MockitoBean
    private UserRepository userRepository;

    @BeforeEach
    void activeLocalAccounts() {
        when(userRepository.findByBrainIdSubject(anyString()))
                .thenReturn(Optional.of(localUser("alice", UserStatus.ACTIVE)));
    }

    private static User localUser(String subject, UserStatus status) {
        return User.register(subject, null, null, NOW).withStatus(status, NOW);
    }

    @DynamicPropertySource
    static void fakeFfmpeg(DynamicPropertyRegistry registry) throws IOException {
        Path fake = Files.createTempFile("ffmpeg", ".sh");
        Files.writeString(fake, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8);
        assertTrue(fake.toFile().setExecutable(true));
        registry.add("right-hand.media.ffmpeg-path", fake::toString);
    }

    @Test
    void anonymousApiRequestsReceiveAJsonUnauthorizedEnvelope() throws Exception {
        mockMvc().perform(get(ApiRoutes.ME))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void anonymousUnknownPagesStillRedirectToTheProviderLogin() throws Exception {
        mockMvc().perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/oauth2/authorization/portal"));
    }

    @Test
    void anonymousShareLinksResolveWithoutASession() throws Exception {
        when(shareRepository.findByToken(any())).thenReturn(Optional.empty());

        mockMvc().perform(get(ApiRoutes.SHARES + "/{token}", "share-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void anonymousSharedAssetContentIsPublic() throws Exception {
        when(assetRepository.findById(any())).thenReturn(Optional.empty());

        mockMvc().perform(get(ApiRoutes.ASSETS + "/{assetId}/content", UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void anonymousAssetIndexesStayProtected() throws Exception {
        mockMvc().perform(get(ApiRoutes.ASSETS + "/canvases/{canvasId}", UNKNOWN_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void authenticatedUsersReadTheirOwnAssetIndexes() throws Exception {
        when(assetRepository.findByCanvas(any())).thenReturn(List.of());

        mockMvc().perform(get(ApiRoutes.ASSETS + "/canvases/{canvasId}", UNKNOWN_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(0));
    }

    @Test
    void disabledAccountSessionsAreInvalidatedAndRejected() throws Exception {
        when(userRepository.findByBrainIdSubject("blocked"))
                .thenReturn(Optional.of(localUser("blocked", UserStatus.DISABLED)));
        MockHttpSession session = new MockHttpSession();

        mockMvc().perform(get(ApiRoutes.ME).session(session).with(user("blocked")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));

        assertTrue(session.isInvalid());
    }

    @Test
    void anonymousActuatorMetricsAreNeverExposed() throws Exception {
        mockMvc().perform(get("/actuator/metrics"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/oauth2/authorization/portal"));
    }

    @Test
    void actuatorInfoStaysPublic() throws Exception {
        mockMvc().perform(get("/actuator/info"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void authenticatedUsersWithoutTheManagementPermissionCannotReadMetrics() throws Exception {
        mockMvc().perform(get("/actuator/metrics"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
