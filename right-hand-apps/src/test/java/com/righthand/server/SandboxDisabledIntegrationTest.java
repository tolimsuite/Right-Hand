package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SandboxDisabledIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void sandboxEndpointsReportNotConfiguredWhenIntegrationIsDisabled() throws Exception {
        mockMvc.perform(get(API_PATH + "/sandbox/sessions")
                        .with(auth("sandbox-disabled-reader-" + UUID.randomUUID(), "sandbox:read")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_NOT_CONFIGURED"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(auth("sandbox-disabled-writer-" + UUID.randomUUID(), "sandbox:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_NOT_CONFIGURED"));
    }
}
