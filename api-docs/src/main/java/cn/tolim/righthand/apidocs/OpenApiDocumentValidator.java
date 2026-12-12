package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class OpenApiDocumentValidator {

    private static final System.Logger LOGGER = System.getLogger(OpenApiDocumentValidator.class.getName());
    private static final List<String> FORBIDDEN_PREFIXES =
            List.of("/actuator", "/error", "/swagger-ui", "/v3/api-docs");

    private final ObjectMapper mapper;

    OpenApiDocumentValidator(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            throw new IllegalArgumentException("Expected arguments: <document> <api-prefix> <version>");
        }
        Path document = Path.of(args[0]);
        new OpenApiDocumentValidator(new ObjectMapper()).validate(document, args[1], args[2]);
        LOGGER.log(System.Logger.Level.INFO, "Validated {0}", document.toAbsolutePath());
    }

    void validate(Path file, String apiPrefix, String version) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Missing OpenAPI document: " + file);
        }
        JsonNode document = mapper.readTree(Files.readString(file));
        String openApiVersion = document.path("openapi").asText("");
        if (!openApiVersion.startsWith("3.0")) {
            throw new IllegalStateException("Unsupported OpenAPI version: " + openApiVersion);
        }
        JsonNode info = document.path("info");
        if (!"Right-Hand".equals(info.path("title").asText())) {
            throw new IllegalStateException("Unexpected OpenAPI title: " + info.path("title").asText());
        }
        if (!version.equals(info.path("version").asText())) {
            throw new IllegalStateException(
                    "OpenAPI version " + info.path("version").asText() + " does not match " + version);
        }
        JsonNode paths = document.path("paths");
        if (paths.size() == 0) {
            throw new IllegalStateException("OpenAPI document has no paths");
        }
        for (Map.Entry<String, JsonNode> entry : paths.properties()) {
            String path = entry.getKey();
            if (!path.startsWith(apiPrefix + "/")) {
                throw new IllegalStateException("Path outside the API prefix: " + path);
            }
            if (path.startsWith(apiPrefix + apiPrefix)) {
                throw new IllegalStateException("Path repeats the API prefix: " + path);
            }
            for (String forbidden : FORBIDDEN_PREFIXES) {
                if (path.equals(forbidden) || path.startsWith(forbidden + "/")) {
                    throw new IllegalStateException("Forbidden path in the public API: " + path);
                }
            }
        }
    }
}
