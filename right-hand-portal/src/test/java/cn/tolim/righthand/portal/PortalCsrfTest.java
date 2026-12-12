package cn.tolim.righthand.portal;

import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import cn.tolim.righthand.request.web.ApiRoutes;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "right-hand.worker.enabled=false"})
class PortalCsrfTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private UserRepository userRepository;

    @BeforeEach
    void activeLocalAccounts() {
        when(userRepository.findByBrainIdSubject(anyString()))
                .thenReturn(Optional.of(User.register("alice", null, null, NOW)
                        .withStatus(UserStatus.ACTIVE, NOW)));
    }

    @DynamicPropertySource
    static void fakeFfmpeg(DynamicPropertyRegistry registry) throws IOException {
        Path fake = Files.createTempFile("ffmpeg", ".sh");
        Files.writeString(fake, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8);
        assertTrue(fake.toFile().setExecutable(true));
        registry.add("right-hand.media.ffmpeg-path", fake::toString);
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void csrfEndpointIssuesTheReadableSpaToken() throws Exception {
        MvcResult result = mockMvc().perform(get(ApiRoutes.SESSION + "/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        assertFalse(cookie.isHttpOnly());
        assertEquals(JsonPath.read(result.getResponse().getContentAsString(), "$.token"), cookie.getValue());
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void stateChangingRequestsWithoutTheCsrfTokenAreForbidden() throws Exception {
        mockMvc().perform(post(ApiRoutes.SESSION_LOGOUT))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void stateChangingRequestsWithTheIssuedTokenSucceed() throws Exception {
        MvcResult issued = mockMvc().perform(get(ApiRoutes.SESSION + "/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String token = JsonPath.read(issued.getResponse().getContentAsString(), "$.token");

        mockMvc().perform(post(ApiRoutes.SESSION_LOGOUT)
                        .cookie(issued.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", token))
                .andExpect(status().isNoContent());
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
