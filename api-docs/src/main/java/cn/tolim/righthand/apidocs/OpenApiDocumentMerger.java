package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class OpenApiDocumentMerger {

    private static final System.Logger LOGGER = System.getLogger(OpenApiDocumentMerger.class.getName());
    private static final String OPENAPI_VERSION = "3.0.1";

    private final ObjectMapper mapper;

    OpenApiDocumentMerger(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 4) {
            throw new IllegalArgumentException("Expected arguments: <output> <api-prefix> <version> <fragment>...");
        }
        Path output = Path.of(args[0]);
        List<Path> inputs = new ArrayList<>();
        for (int index = 3; index < args.length; index++) {
            inputs.add(Path.of(args[index]));
        }
        new OpenApiDocumentMerger(new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS))
                .merge(output, inputs, args[1], args[2]);
        LOGGER.log(System.Logger.Level.INFO, "Generated {0}", output.toAbsolutePath());
    }

    void merge(Path output, List<Path> inputs, String apiPrefix, String version) throws IOException {
        ObjectNode document = mapper.createObjectNode();
        document.put("openapi", OPENAPI_VERSION);

        ObjectNode info = document.putObject("info");
        info.put("title", "Right-Hand");
        info.put("description", "Right-Hand control-plane API");
        info.put("version", version);

        ObjectNode server = document.putArray("servers").addObject();
        server.put("url", "http://localhost:8080");
        server.put("description", "Right-Hand control plane");

        ObjectNode paths = document.putObject("paths");
        ObjectNode schemas = document.putObject("components").putObject("schemas");
        Set<String> tags = new TreeSet<>();

        for (Path input : inputs) {
            JsonNode fragment = mapper.readTree(Files.readString(input));
            for (Map.Entry<String, JsonNode> entry : fragment.path("paths").properties()) {
                String path = entry.getKey();
                if (!path.startsWith(apiPrefix + "/")) {
                    throw new IllegalStateException("Fragment path does not start with " + apiPrefix + ": " + path);
                }
                if (paths.has(path)) {
                    mergeOperations((ObjectNode) paths.get(path), entry.getValue(), path);
                    continue;
                }
                paths.set(path, entry.getValue());
            }
            fragment.path("tags").forEach(tag -> tags.add(tag.path("name").asText()));
            for (Map.Entry<String, JsonNode> entry : fragment.path("components").path("schemas").properties()) {
                if (schemas.has(entry.getKey())) {
                    mergeSchema(schemas, entry.getKey(), entry.getValue());
                    continue;
                }
                schemas.set(entry.getKey(), entry.getValue());
            }
        }

        ArrayNode tagArray = document.putArray("tags");
        tags.forEach(name -> tagArray.addObject().put("name", name));

        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output, toJson(document) + System.lineSeparator());
    }

    private static void mergeOperations(ObjectNode target, JsonNode fragment, String path) {
        for (Map.Entry<String, JsonNode> entry : fragment.properties()) {
            if (target.has(entry.getKey())) {
                // Shared endpoints (for example the CSRF token) appear identically in both services.
                if (!target.get(entry.getKey()).equals(entry.getValue())) {
                    throw new IllegalStateException("Conflicting operation " + entry.getKey() + " " + path);
                }
                continue;
            }
            target.set(entry.getKey(), entry.getValue());
        }
    }

    private static void mergeSchema(ObjectNode schemas, String name, JsonNode schema) {
        // Both services reference shared transport types; an identical shape is the same schema, a different one is a conflict.
        if (!schemas.get(name).equals(schema)) {
            throw new IllegalStateException("Conflicting schema: " + name);
        }
    }

    String toJson(JsonNode document) throws IOException {
        DefaultIndenter indenter = new DefaultIndenter("  ", "\n");
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter();
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        return mapper.writer().with(printer).writeValueAsString(document);
    }
}
