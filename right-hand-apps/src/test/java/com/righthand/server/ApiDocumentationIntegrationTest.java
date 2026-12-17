package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiDocumentationIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiDocumentExposesAuthenticatedBusinessApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").isString())
                .andExpect(jsonPath("$.info.title").isString())
                .andExpect(jsonPath("$.paths['" + API_PATH + "/model-catalog']").exists())
                .andExpect(jsonPath("$.paths['" + API_PATH + "/assistant/sessions/{sessionId}/completions']").exists());
    }
}
