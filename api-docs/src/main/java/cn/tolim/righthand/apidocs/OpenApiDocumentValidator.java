package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OpenApiDocumentValidator {
    private static final System.Logger LOGGER = System.getLogger(OpenApiDocumentValidator.class.getName());
    private static final String SCHEMA_REF_PREFIX = "#/components/schemas/";
    private static final String TITLE = "Right-Hand API";
    private static final Set<String> HTTP_METHODS =
            Set.of("get", "put", "post", "delete", "options", "head", "patch", "trace");
    private static final Set<String> FORBIDDEN_PATH_SEGMENTS =
            Set.of("/actuator", "/error", "/swagger-ui", "/v3/api-docs");
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}/]+)}");

    private final ObjectMapper mapper;

    OpenApiDocumentValidator(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            throw new IllegalArgumentException("Expected arguments: <document> <api-prefix> <version>");
        }
        new OpenApiDocumentValidator(new ObjectMapper()).validate(Path.of(args[0]), args[1], args[2]);
        LOGGER.log(System.Logger.Level.INFO, "Validated {0}", Path.of(args[0]).toAbsolutePath());
    }

    void validate(Path file, String apiPrefix, String version) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Missing OpenAPI document: " + file);
        }
        JsonNode document = mapper.readTree(Files.readString(file));
        if (!document.isObject()) {
            throw new IllegalStateException("OpenAPI document is not a JSON object: " + file);
        }
        String openApiVersion = document.path("openapi").asText("");
        if (!openApiVersion.startsWith("3.0")) {
            throw new IllegalStateException("Unsupported OpenAPI version: " + openApiVersion);
        }
        JsonNode info = requireObject(document, "info");
        if (!TITLE.equals(info.path("title").asText())) {
            throw new IllegalStateException(
                    "Unexpected OpenAPI title: " + info.path("title").asText());
        }
        if (!version.equals(info.path("version").asText())) {
            throw new IllegalStateException(
                    "OpenAPI version " + info.path("version").asText() + " does not match " + version);
        }
        JsonNode paths = requireObject(document, "paths");
        if (paths.isEmpty()) {
            throw new IllegalStateException("OpenAPI document has no paths");
        }
        Set<String> operationIds = new HashSet<>();
        Iterator<Map.Entry<String, JsonNode>> pathEntries = paths.fields();
        while (pathEntries.hasNext()) {
            Map.Entry<String, JsonNode> pathEntry = pathEntries.next();
            String path = pathEntry.getKey();
            if (!path.startsWith("/") || path.startsWith("//")) {
                throw new IllegalStateException("Invalid path: " + path);
            }
            if (path.startsWith(apiPrefix + apiPrefix)) {
                throw new IllegalStateException("Path repeats " + apiPrefix + ": " + path);
            }
            if (!path.equals(apiPrefix) && !path.startsWith(apiPrefix + "/")) {
                throw new IllegalStateException("Path outside " + apiPrefix + ": " + path);
            }
            String route = path.substring(apiPrefix.length());
            if (route.equals("/api") || route.startsWith("/api/")) {
                throw new IllegalStateException("Redundant api segment after " + apiPrefix + ": " + path);
            }
            if (route.contains("right-hand")) {
                throw new IllegalStateException("Redundant right-hand segment after " + apiPrefix + ": " + path);
            }
            for (String segment : FORBIDDEN_PATH_SEGMENTS) {
                if (path.equals(segment) || path.startsWith(segment + "/")) {
                    throw new IllegalStateException("Forbidden path segment '" + segment + "': " + path);
                }
            }
            JsonNode pathItem = pathEntry.getValue();
            if (!pathItem.isObject()) {
                throw new IllegalStateException("Path item is not an object: " + path);
            }
            Iterator<String> methodNames = pathItem.fieldNames();
            while (methodNames.hasNext()) {
                String method = methodNames.next();
                if (!HTTP_METHODS.contains(method)) {
                    continue;
                }
                JsonNode operation = pathItem.get(method);
                if (!operation.isObject()) {
                    throw new IllegalStateException("Operation is not an object: " + method + " " + path);
                }
                validateOperation(method, path, operation, operationIds);
            }
        }

        JsonNode schemas = document.path("components").path("schemas");
        if (!schemas.isObject()) {
            throw new IllegalStateException("OpenAPI document has no components.schemas");
        }
        Set<String> schemaNames = new TreeSet<>();
        schemas.fieldNames().forEachRemaining(schemaNames::add);

        Set<String> references = new TreeSet<>();
        collectReferences(paths, references);
        collectReferences(schemas, references);
        Set<String> unresolved = new TreeSet<>(references);
        unresolved.removeAll(schemaNames);
        if (!unresolved.isEmpty()) {
            throw new IllegalStateException("Unresolved schema references: " + unresolved);
        }
        Set<String> unreferenced = new TreeSet<>(schemaNames);
        unreferenced.removeAll(references);
        if (!unreferenced.isEmpty()) {
            throw new IllegalStateException("Unreferenced schemas: " + unreferenced);
        }
    }

    private void validateOperation(String method, String path, JsonNode operation, Set<String> operationIds) {
        String operationId = operation.path("operationId").asText("");
        if (operationId.isBlank()) {
            throw new IllegalStateException("Missing operationId: " + method + " " + path);
        }
        if (!operationIds.add(operationId)) {
            throw new IllegalStateException("Duplicate operationId: " + operationId);
        }
        JsonNode responses = operation.get("responses");
        if (responses == null || !responses.isObject() || responses.isEmpty()) {
            throw new IllegalStateException("Missing responses: " + method + " " + path);
        }
        Set<String> declaredPathVariables = pathVariables(path);
        Set<String> pathVariables = new HashSet<>(declaredPathVariables);
        Set<String> parameters = new HashSet<>();
        JsonNode parameterNodes = operation.get("parameters");
        if (parameterNodes != null) {
            if (!parameterNodes.isArray()) {
                throw new IllegalStateException("Operation parameters must be an array: " + operationId);
            }
            for (JsonNode parameter : parameterNodes) {
                String name = parameter.path("name").asText("");
                String location = parameter.path("in").asText("");
                if (name.isBlank() || location.isBlank()) {
                    throw new IllegalStateException("Parameter without name/in: " + operationId);
                }
                if (!parameters.add(location + ":" + name)) {
                    throw new IllegalStateException("Duplicate parameter " + name + ": " + operationId);
                }
                if ("path".equals(location)) {
                    if (!declaredPathVariables.contains(name)) {
                        throw new IllegalStateException(
                                "Path parameter not present in path: " + name + " " + method + " " + path);
                    }
                    if (!parameter.path("required").asBoolean(false)) {
                        throw new IllegalStateException("Path parameter is not required: " + name);
                    }
                    pathVariables.remove(name);
                }
            }
        }
        if (!pathVariables.isEmpty()) {
            throw new IllegalStateException("Missing path parameters " + pathVariables + ": " + operationId);
        }
        JsonNode tags = operation.get("tags");
        if (tags != null) {
            if (!tags.isArray()) {
                throw new IllegalStateException("Operation tags must be an array: " + operationId);
            }
            for (JsonNode tag : tags) {
                if (!tag.isTextual() || tag.asText().isBlank()) {
                    throw new IllegalStateException("Operation has a blank tag: " + operationId);
                }
            }
        }
    }

    private Set<String> pathVariables(String path) {
        Set<String> variables = new HashSet<>();
        Matcher matcher = PATH_VARIABLE.matcher(path);
        while (matcher.find()) {
            variables.add(matcher.group(1));
        }
        return variables;
    }

    private void collectReferences(JsonNode node, Set<String> references) {
        if (node.isObject()) {
            JsonNode reference = node.get("$ref");
            if (reference != null && reference.isTextual() && reference.asText().startsWith(SCHEMA_REF_PREFIX)) {
                references.add(reference.asText().substring(SCHEMA_REF_PREFIX.length()));
            }
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                collectReferences(fields.next().getValue(), references);
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                collectReferences(child, references);
            }
        }
    }

    private JsonNode requireObject(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || !value.isObject()) {
            throw new IllegalStateException("Missing OpenAPI object: " + field);
        }
        return value;
    }
}
