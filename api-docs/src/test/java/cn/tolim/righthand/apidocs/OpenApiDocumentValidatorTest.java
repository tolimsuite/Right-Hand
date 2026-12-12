package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiDocumentValidatorTest {

    private static final String PREFIX = "/apis/right-hand.tolim.cn/v1";

    @Test
    void acceptsADocumentUnderTheApiPrefix(@TempDir Path directory) throws Exception {
        Path document = document(directory, PREFIX);

        assertDoesNotThrow(() -> new OpenApiDocumentValidator(new ObjectMapper())
                .validate(document, PREFIX, "v1"));
    }

    @Test
    void rejectsAnUnprefixedPath(@TempDir Path directory) throws Exception {
        Path document = document(directory, "/v1");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new OpenApiDocumentValidator(new ObjectMapper()).validate(document, PREFIX, "v1"));

        assertTrue(failure.getMessage().contains("/v1/tasks"));
    }

    @Test
    void rejectsAMismatchedVersion(@TempDir Path directory) throws Exception {
        Path document = document(directory, PREFIX);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new OpenApiDocumentValidator(new ObjectMapper()).validate(document, PREFIX, "v2"));

        assertTrue(failure.getMessage().contains("does not match"));
    }

    private static Path document(Path directory, String pathPrefix) throws Exception {
        Path document = directory.resolve("apis_api_v1.json");
        Files.writeString(document, """
                {
                  "openapi": "3.0.1",
                  "info": {"title": "Right-Hand", "version": "v1"},
                  "paths": {"%s/tasks": {"get": {}}}
                }
                """.formatted(pathPrefix));
        return document;
    }
}
