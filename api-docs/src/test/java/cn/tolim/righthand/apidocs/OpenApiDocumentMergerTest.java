package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiDocumentMergerTest {

    private static final String PREFIX = "/apis/right-hand.tolim.cn/v1";

    @Test
    void mergesFragmentUnderTheApiPrefix(@TempDir Path directory) throws Exception {
        Path fragment = fragment(directory, """
                {
                  "openapi": "3.0.1",
                  "paths": {"%s/tasks": {"get": {}}},
                  "components": {"schemas": {"TaskView": {"type": "object"}}},
                  "tags": [{"name": "Tasks"}]
                }
                """.formatted(PREFIX));
        Path output = directory.resolve("openapi/v3_0/apis_api_v1.json");

        new OpenApiDocumentMerger(new ObjectMapper()).merge(output, List.of(fragment), PREFIX, "v1");

        JsonNode document = new ObjectMapper().readTree(Files.readString(output));
        assertEquals("3.0.1", document.path("openapi").asText());
        assertEquals("Right-Hand", document.path("info").path("title").asText());
        assertEquals("v1", document.path("info").path("version").asText());
        assertTrue(document.path("paths").has(PREFIX + "/tasks"));
        assertTrue(document.path("components").path("schemas").has("TaskView"));
        assertTrue(document.path("tags").toString().contains("Tasks"));
    }

    @Test
    void rejectsPathsOutsideTheApiPrefix(@TempDir Path directory) throws Exception {
        Path fragment = fragment(directory, """
                {"openapi": "3.0.1", "paths": {"/v1/tasks": {"get": {}}}}
                """);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new OpenApiDocumentMerger(new ObjectMapper())
                        .merge(directory.resolve("out.json"), List.of(fragment), PREFIX, "v1"));

        assertTrue(failure.getMessage().contains("/v1/tasks"));
    }

    @Test
    void mergesDisjointMethodsOfTheSamePath(@TempDir Path directory) throws Exception {
        Path portal = fragment(directory.resolve("portal"), """
                {"openapi": "3.0.1", "paths": {"%s/limits": {"get": {"operationId": "readLimits"}}}}
                """.formatted(PREFIX));
        Path mgt = fragment(directory.resolve("mgt"), """
                {"openapi": "3.0.1", "paths": {"%s/limits": {"put": {"operationId": "updateLimits"}}}}
                """.formatted(PREFIX));
        Path output = directory.resolve("out.json");

        new OpenApiDocumentMerger(new ObjectMapper()).merge(output, List.of(portal, mgt), PREFIX, "v1");

        JsonNode limits = new ObjectMapper().readTree(Files.readString(output))
                .path("paths").path(PREFIX + "/limits");
        assertEquals("readLimits", limits.path("get").path("operationId").asText());
        assertEquals("updateLimits", limits.path("put").path("operationId").asText());
    }

    @Test
    void rejectsDuplicateOperationsOfTheSamePath(@TempDir Path directory) throws Exception {
        Path portal = fragment(directory.resolve("portal"), """
                {"openapi": "3.0.1", "paths": {"%s/limits": {"get": {"operationId": "readLimits"}}}}
                """.formatted(PREFIX));
        Path mgt = fragment(directory.resolve("mgt"), """
                {"openapi": "3.0.1", "paths": {"%s/limits": {"get": {"operationId": "adminLimits"}}}}
                """.formatted(PREFIX));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new OpenApiDocumentMerger(new ObjectMapper())
                        .merge(directory.resolve("out.json"), List.of(portal, mgt), PREFIX, "v1"));

        assertTrue(failure.getMessage().contains("get " + PREFIX + "/limits"));
    }

    @Test
    void reusesIdenticalOperationsAcrossFragments(@TempDir Path directory) throws Exception {
        String body = """
                {"openapi": "3.0.1", "paths": {"%s/session/csrf": {"get": {"operationId": "csrfToken"}}}}
                """.formatted(PREFIX);
        Path portal = fragment(directory.resolve("portal"), body);
        Path mgt = fragment(directory.resolve("mgt"), body);
        Path output = directory.resolve("out.json");

        new OpenApiDocumentMerger(new ObjectMapper()).merge(output, List.of(portal, mgt), PREFIX, "v1");

        JsonNode csrf = new ObjectMapper().readTree(Files.readString(output))
                .path("paths").path(PREFIX + "/session/csrf");
        assertEquals("csrfToken", csrf.path("get").path("operationId").asText());
    }

    @Test
    void reusesIdenticalSchemasAcrossFragments(@TempDir Path directory) throws Exception {
        Path portal = fragment(directory.resolve("portal"), """
                {"openapi": "3.0.1", "paths": {},
                 "components": {"schemas": {"LimitsView": {"type": "object"}}}}
                """);
        Path mgt = fragment(directory.resolve("mgt"), """
                {"openapi": "3.0.1", "paths": {},
                 "components": {"schemas": {"LimitsView": {"type": "object"}}}}
                """);
        Path output = directory.resolve("out.json");

        new OpenApiDocumentMerger(new ObjectMapper()).merge(output, List.of(portal, mgt), PREFIX, "v1");

        JsonNode schemas = new ObjectMapper().readTree(Files.readString(output))
                .path("components").path("schemas");
        assertEquals("object", schemas.path("LimitsView").path("type").asText());
    }

    @Test
    void rejectsConflictingSchemasAcrossFragments(@TempDir Path directory) throws Exception {
        Path portal = fragment(directory.resolve("portal"), """
                {"openapi": "3.0.1", "paths": {},
                 "components": {"schemas": {"LimitsView": {"type": "object"}}}}
                """);
        Path mgt = fragment(directory.resolve("mgt"), """
                {"openapi": "3.0.1", "paths": {},
                 "components": {"schemas": {"LimitsView": {"type": "string"}}}}
                """);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new OpenApiDocumentMerger(new ObjectMapper())
                        .merge(directory.resolve("out.json"), List.of(portal, mgt), PREFIX, "v1"));

        assertTrue(failure.getMessage().contains("LimitsView"));
    }

    private static Path fragment(Path directory, String json) throws Exception {
        Files.createDirectories(directory);
        Path fragment = directory.resolve("api.json");
        Files.writeString(fragment, json);
        return fragment;
    }
}
