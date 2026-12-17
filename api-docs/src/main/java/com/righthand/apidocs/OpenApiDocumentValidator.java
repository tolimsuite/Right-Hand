package com.righthand.apidocs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class OpenApiDocumentValidator {

  private static final System.Logger LOGGER =
      System.getLogger(OpenApiDocumentValidator.class.getName());

  private static final String SCHEMA_REF_PREFIX = "#/components/schemas/";
  private static final String WELL_KNOWN_PREFIX = "/.well-known/";

  private static final List<String> FORBIDDEN_PATH_SEGMENTS =
      List.of("/actuator", "/error", "/swagger-ui", "/v3/api-docs");

  private static final List<String> HTTP_METHODS =
      List.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

  private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}/]+)}");
  private static final Pattern AUTO_GENERATED_OPERATION_ID = Pattern.compile(".*_\\d+$");

  private final JsonMapper mapper;

  OpenApiDocumentValidator(JsonMapper mapper) {
    this.mapper = mapper;
  }

  public static void main(String[] args) throws IOException {
    if (args.length != 3) {
      throw new IllegalArgumentException(
          "Expected arguments: <document> <api-prefix> <version>");
    }
    Path document = Path.of(args[0]);
    new OpenApiDocumentValidator(JsonMapper.builder().build())
        .validate(document, args[1], args[2]);
    LOGGER.log(System.Logger.Level.INFO, "Validated {0}", document.toAbsolutePath());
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
    if (!"Right-Hand".equals(info.path("title").asText())) {
      throw new IllegalStateException("Unexpected OpenAPI title: " + info.path("title").asText());
    }
    if (!version.equals(info.path("version").asText())) {
      throw new IllegalStateException(
          "OpenAPI version " + info.path("version").asText() + " does not match " + version);
    }

    JsonNode paths = requireObject(document, "paths");
    if (paths.size() == 0) {
      throw new IllegalStateException("OpenAPI document has no paths");
    }
      Set<String> operationIds = new HashSet<>();
      for (Map.Entry<String, JsonNode> pathEntry : paths.properties().stream().toList()) {
        String path = pathEntry.getKey();
        if (path.startsWith(apiPrefix + apiPrefix)) {
          throw new IllegalStateException("Path repeats " + apiPrefix + ": " + path);
        }
        if (!isAllowedPath(path, apiPrefix)) {
          throw new IllegalStateException("Path outside " + apiPrefix + ": " + path);
        }
        for (String segment : FORBIDDEN_PATH_SEGMENTS) {
          if (hasPathSegment(path, segment)) {
            throw new IllegalStateException("Forbidden path segment '" + segment + "': " + path);
          }
        }
      JsonNode pathItem = pathEntry.getValue();
      if (!pathItem.isObject()) {
        throw new IllegalStateException("Path item is not an object: " + path);
      }
      for (String method : HTTP_METHODS) {
        JsonNode operation = pathItem.get(method);
        if (operation == null) {
          continue;
        }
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
    schemas.propertyStream().forEach(entry -> schemaNames.add(entry.getKey()));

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

  private void validateOperation(
      String method, String path, JsonNode operation, Set<String> operationIds) {
    String operationId = operation.path("operationId").asText("");
    if (operationId.isBlank()) {
      throw new IllegalStateException("Missing operationId: " + method + " " + path);
    }
    if (!operationIds.add(operationId)) {
      throw new IllegalStateException("Duplicate operationId: " + operationId);
    }
    if (AUTO_GENERATED_OPERATION_ID.matcher(operationId).matches()) {
      throw new IllegalStateException("Auto-generated operationId suffix: " + operationId);
    }
    JsonNode responses = operation.get("responses");
    if (responses == null || !responses.isObject() || responses.size() == 0) {
      throw new IllegalStateException("Missing responses: " + method + " " + path);
    }
    Set<String> pathVariables = pathVariables(path);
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
          if (!parameter.path("required").asBoolean(false)) {
            throw new IllegalStateException("Path parameter is not required: " + name);
          }
          pathVariables.remove(name);
        }
      }
    }
    if (!pathVariables.isEmpty()) {
      throw new IllegalStateException(
          "Missing path parameters " + pathVariables + ": " + operationId);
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
    Set<String> variables = new TreeSet<>();
    Matcher matcher = PATH_VARIABLE.matcher(path);
    while (matcher.find()) {
      variables.add(matcher.group(1));
    }
    return variables;
  }

  private void collectReferences(JsonNode node, Set<String> references) {
    if (node.isObject()) {
      JsonNode reference = node.get("$ref");
      if (reference != null
          && reference.isTextual()
          && reference.asText().startsWith(SCHEMA_REF_PREFIX)) {
        references.add(reference.asText().substring(SCHEMA_REF_PREFIX.length()));
      }
      for (Map.Entry<String, JsonNode> entry : node.propertyStream().toList()) {
        collectReferences(entry.getValue(), references);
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

  private boolean isAllowedPath(String path, String apiPrefix) {
    return isApiPath(path, apiPrefix) || path.startsWith(WELL_KNOWN_PREFIX);
  }

  private boolean isApiPath(String path, String apiPrefix) {
    return path.startsWith(apiPrefix + "/") && !path.startsWith(apiPrefix + apiPrefix + "/");
  }

  private boolean hasPathSegment(String path, String segment) {
    return ("/" + path + "/").contains(segment + "/");
  }
}
