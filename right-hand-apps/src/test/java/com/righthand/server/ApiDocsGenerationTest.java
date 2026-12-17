package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("api-docs")
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class ApiDocsGenerationTest {
    static final String OUTPUT_PROPERTY = "right-hand.api-docs.output";

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void registerOpenApiProperties(DynamicPropertyRegistry registry) {
        registry.add("springdoc.api-docs.enabled", () -> true);
        registry.add("springdoc.api-docs.path", () -> "/v3/api-docs");
        registry.add("springdoc.swagger-ui.enabled", () -> false);
        registry.add("springdoc.api-docs.version", () -> "OPENAPI_3_0");
        registry.add("springdoc.writer-with-order-by-keys", () -> true);
    }

    @Test
    void generatesOpenApiFragment() throws Exception {
        String body = mockMvc
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        JsonNode document = JsonMapper.builder().build().readTree(body);
        assertThat(document.path("openapi").asText()).startsWith("3.0");
        assertThat(document.path("info").path("title").asText()).isEqualTo("Right-Hand");
        assertThat(document.path("paths").size()).isPositive();

        writeFragment(body);
    }

    private void writeFragment(String body) throws IOException {
        Path output = Path.of(System.getProperty(OUTPUT_PROPERTY, "build/api-docs/server.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, body, StandardCharsets.UTF_8);
    }
}
