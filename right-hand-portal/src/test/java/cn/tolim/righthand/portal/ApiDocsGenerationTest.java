package cn.tolim.righthand.portal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("api-docs")
@SpringBootTest(properties = {"spring.flyway.enabled=false", "right-hand.worker.enabled=false"})
class ApiDocsGenerationTest {

    private static final String OUTPUT_PROPERTY = "right-hand.api-docs.output";

    @Autowired
    private WebApplicationContext context;

    @DynamicPropertySource
    static void fakeFfmpeg(DynamicPropertyRegistry registry) throws IOException {
        Path fake = Files.createTempFile("ffmpeg", ".sh");
        Files.writeString(fake, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8);
        assertTrue(fake.toFile().setExecutable(true));
        registry.add("right-hand.media.ffmpeg-path", fake::toString);
    }

    @Test
    void generatesOpenApiFragment() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode document = new ObjectMapper().readTree(body);
        assertTrue(document.path("paths").size() > 0);
        JsonNode eventResponses = document.path("paths")
                .path("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events").path("get").path("responses");
        assertTrue(eventResponses.has("410"));
        Path output = Path.of(System.getProperty(OUTPUT_PROPERTY, "build/api-docs/portal.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, body, StandardCharsets.UTF_8);
    }
}
