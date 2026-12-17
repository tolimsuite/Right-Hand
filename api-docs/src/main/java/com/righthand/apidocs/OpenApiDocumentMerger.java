package com.righthand.apidocs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

public final class OpenApiDocumentMerger {

  private static final System.Logger LOGGER =
      System.getLogger(OpenApiDocumentMerger.class.getName());

  static final String OPENAPI_VERSION = "3.0.1";
  static final String SCHEMA_REF_PREFIX = "#/components/schemas/";

  private static final List<String> HTTP_METHODS =
      List.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

  private final ObjectMapper mapper;

  OpenApiDocumentMerger(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  public static void main(String[] args) throws IOException {
    if (args.length < 4) {
      throw new IllegalArgumentException(
          "Expected arguments: <output> <api-prefix> <version> <fragment>...");
    }
    Path output = Path.of(args[0]);
    List<Path> inputs = new ArrayList<>();
    for (int index = 3; index < args.length; index++) {
      inputs.add(Path.of(args[index]));
    }
    new OpenApiDocumentMerger(
            JsonMapper.builder().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build())
        .merge(output, inputs, args[1], args[2]);
    LOGGER.log(System.Logger.Level.INFO, "Generated {0}", output.toAbsolutePath());
  }

  void merge(Path output, List<Path> inputs, String apiPrefix, String version) throws IOException {
    List<InputDocument> documents = readDocuments(inputs);
    resolveSchemaNameCollisions(documents);
    Map<String, ObjectNode> paths = mergePaths(documents, apiPrefix);
    Map<String, ObjectNode> schemas = mergeSchemas(documents, paths);
    Map<String, ObjectNode> tags = collectTags(documents, paths);
    Map<String, ObjectNode> securitySchemes = mergeSecuritySchemes(documents);

    ObjectNode document = mapper.createObjectNode();
    document.put("openapi", OPENAPI_VERSION);

    ObjectNode info = document.putObject("info");
    info.put("title", "Right-Hand");
    info.put("description", "Right-Hand AI canvas platform API");
    info.put("version", version);

    ArrayNode servers = document.putArray("servers");
    ObjectNode server = servers.addObject();
    server.put("url", "/");
    server.put("description", "Right-Hand API origin; use the public domain of the deployed platform");

    ArrayNode tagArray = document.putArray("tags");
    tags.values().forEach(tagArray::add);

    ObjectNode pathObject = document.putObject("paths");
    paths.forEach(pathObject::set);

    ObjectNode components = document.putObject("components");
    ObjectNode schemaObject = components.putObject("schemas");
    schemas.forEach(schemaObject::set);
    if (!securitySchemes.isEmpty()) {
      ObjectNode securityObject = components.putObject("securitySchemes");
      securitySchemes.forEach(securityObject::set);
    }

    Files.createDirectories(output.toAbsolutePath().getParent());
    Files.writeString(output, toJson(document) + System.lineSeparator());
  }

  String toJson(JsonNode document) throws IOException {
    DefaultIndenter indenter = new DefaultIndenter("  ", "\n");
    DefaultPrettyPrinter printer = new DefaultPrettyPrinter();
    printer.indentObjectsWith(indenter);
    printer.indentArraysWith(indenter);
    return mapper.writer().with(printer).writeValueAsString(document);
  }

  private List<InputDocument> readDocuments(List<Path> inputs) throws IOException {
    List<InputDocument> documents = new ArrayList<>();
    for (Path input : inputs) {
      if (!Files.isRegularFile(input)) {
        throw new IllegalStateException("Missing OpenAPI fragment: " + input);
      }
      JsonNode parsed = mapper.readTree(Files.readString(input));
      if (!(parsed instanceof ObjectNode document)) {
        throw new IllegalStateException("OpenAPI fragment is not a JSON object: " + input);
      }
      String openApiVersion = document.path("openapi").asText("");
      if (!openApiVersion.startsWith("3.0")) {
        throw new IllegalStateException(
            "Unsupported OpenAPI version in " + input + ": " + openApiVersion);
      }
      String fileName = input.getFileName().toString();
      String label =
          fileName.endsWith(".json")
              ? fileName.substring(0, fileName.length() - ".json".length())
              : fileName;
      documents.add(new InputDocument(label, document));
    }
    return documents;
  }

  private void resolveSchemaNameCollisions(List<InputDocument> documents) {
    Map<String, ObjectNode> seen = new TreeMap<>();
    for (InputDocument document : documents) {
      JsonNode schemasNode = document.root().path("components").path("schemas");
      if (!schemasNode.isObject()) {
        continue;
      }
      ObjectNode schemas = (ObjectNode) schemasNode;
      for (String name : schemaDependencyOrder(schemas)) {
        JsonNode schema = schemas.get(name);
        if (schema == null || !schema.isObject()) {
          continue;
        }
        ObjectNode existing = seen.get(name);
        if (existing == null) {
          seen.put(name, (ObjectNode) schema.deepCopy());
          continue;
        }
        String currentName = name;
        if (!schemasCompatible(existing, schema)) {
          currentName = uniqueSchemaName(document.schemaPrefix() + name, schemas, seen.keySet());
          renameSchema(document.root(), name, currentName);
          schema = schemas.get(currentName);
        }
        ObjectNode target = seen.get(currentName);
        if (target == null) {
          seen.put(currentName, (ObjectNode) schema.deepCopy());
        } else {
          mergeCompatible(target, (ObjectNode) schema, currentName);
        }
      }
    }
  }

  private List<String> schemaDependencyOrder(ObjectNode schemas) {
    List<String> order = new ArrayList<>();
    List<String> names = new ArrayList<>(schemas.properties().stream().map(Map.Entry::getKey).toList());
    Collections.sort(names);
    Set<String> visited = new HashSet<>();
    Set<String> visiting = new HashSet<>();
    for (String name : names) {
      visitSchema(name, schemas, visited, visiting, order);
    }
    return order;
  }

  private void visitSchema(
      String name, ObjectNode schemas, Set<String> visited, Set<String> visiting, List<String> order) {
    if (visited.contains(name) || !schemas.has(name) || !schemas.get(name).isObject()) {
      return;
    }
    if (!visiting.add(name)) {
      return;
    }
    for (String reference : collectReferences(schemas.get(name))) {
      if (schemas.has(reference)) {
        visitSchema(reference, schemas, visited, visiting, order);
      }
    }
    visiting.remove(name);
    if (visited.add(name)) {
      order.add(name);
    }
  }

  private boolean schemasCompatible(JsonNode first, JsonNode second) {
    if (first.equals(second)) {
      return true;
    }
    if (first.isObject() && second.isObject()) {
      if (first.isEmpty() || second.isEmpty()) {
        return true;
      }
      Set<String> firstFields = fieldNames(first);
      Set<String> secondFields = fieldNames(second);
      if (!firstFields.equals(secondFields)) {
        return false;
      }
      for (String field : firstFields) {
        if (!schemasCompatible(first.get(field), second.get(field))) {
          return false;
        }
      }
      return true;
    }
    if (first.isArray() && second.isArray()) {
      if (first.size() != second.size()) {
        return false;
      }
      for (int index = 0; index < first.size(); index++) {
        if (!schemasCompatible(first.get(index), second.get(index))) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  private Set<String> fieldNames(JsonNode node) {
    Set<String> names = new TreeSet<>();
    node.properties().forEach(entry -> names.add(entry.getKey()));
    return names;
  }

  private String uniqueSchemaName(String base, ObjectNode schemas, Set<String> seen) {
    String candidate = base;
    int suffix = 2;
    while (schemas.has(candidate) || seen.contains(candidate)) {
      candidate = base + "_" + suffix;
      suffix++;
    }
    return candidate;
  }

  private void renameSchema(ObjectNode root, String oldName, String newName) {
    ObjectNode schemas = (ObjectNode) root.path("components").path("schemas");
    JsonNode schema = schemas.remove(oldName);
    if (schema == null) {
      throw new IllegalStateException("Missing schema to rename: " + oldName);
    }
    schemas.set(newName, schema);
    rewriteSchemaReferences(root, oldName, newName);
  }

  private void rewriteSchemaReferences(JsonNode node, String oldName, String newName) {
    if (node.isObject()) {
      ObjectNode object = (ObjectNode) node;
      JsonNode reference = object.get("$ref");
      if (reference != null
          && reference.isTextual()
          && reference.asText().equals(SCHEMA_REF_PREFIX + oldName)) {
        object.put("$ref", SCHEMA_REF_PREFIX + newName);
      }
      for (Map.Entry<String, JsonNode> entry : object.properties()) {
        rewriteSchemaReferences(entry.getValue(), oldName, newName);
      }
    } else if (node.isArray()) {
      for (JsonNode child : node) {
        rewriteSchemaReferences(child, oldName, newName);
      }
    }
  }

  private Map<String, ObjectNode> mergePaths(List<InputDocument> documents, String apiPrefix) {
    Map<String, ObjectNode> merged = new TreeMap<>();
    Set<String> reservedOperationIds = collectOperationIds(documents, apiPrefix);
    Set<String> operationIds = new HashSet<>();
    for (InputDocument document : documents) {
      JsonNode paths = document.root().get("paths");
      if (paths == null || !paths.isObject()) {
        continue;
      }
      List<String> pathNames =
          new ArrayList<>(paths.properties().stream().map(Map.Entry::getKey).toList());
      Collections.sort(pathNames);
      for (String pathName : pathNames) {
        if (!isApiPath(pathName, apiPrefix)) {
          continue;
        }
        ObjectNode sourcePath = (ObjectNode) paths.get(pathName);
        ObjectNode targetPath = merged.computeIfAbsent(pathName, key -> mapper.createObjectNode());
        mergePathItem(targetPath, sourcePath, pathName, reservedOperationIds, operationIds);
      }
    }
    return merged;
  }

  private Set<String> collectOperationIds(List<InputDocument> documents, String apiPrefix) {
    Set<String> operationIds = new HashSet<>();
    for (InputDocument document : documents) {
      JsonNode paths = document.root().get("paths");
      if (paths == null || !paths.isObject()) {
        continue;
      }
      for (Map.Entry<String, JsonNode> pathEntry : paths.properties()) {
        if (!isApiPath(pathEntry.getKey(), apiPrefix)) {
          continue;
        }
        for (String method : HTTP_METHODS) {
          JsonNode operationId = pathEntry.getValue().path(method).get("operationId");
          if (operationId != null && operationId.isTextual()) {
            operationIds.add(operationId.asText());
          }
        }
      }
    }
    return operationIds;
  }

  private void mergePathItem(
      ObjectNode target,
      ObjectNode source,
      String pathName,
      Set<String> reservedOperationIds,
      Set<String> operationIds) {
    for (Map.Entry<String, JsonNode> entry : source.properties()) {
      String field = entry.getKey();
      JsonNode value = entry.getValue();
      if (HTTP_METHODS.contains(field) && value.isObject()) {
        ObjectNode operation = (ObjectNode) value.deepCopy();
        JsonNode existing = target.get(field);
        if (existing != null) {
          if (!operationsEqual(existing, operation)) {
            LOGGER.log(
                System.Logger.Level.WARNING,
                "Conflicting {0} operation for {1}; keeping the first definition",
                field,
                pathName);
          }
          continue;
        }
        ensureUniqueOperationId(operation, reservedOperationIds, operationIds);
        target.set(field, operation);
        continue;
      }
      if ("parameters".equals(field) && value.isArray()) {
        mergeParameters(target, (ArrayNode) value, pathName);
        continue;
      }
      JsonNode existing = target.get(field);
      if (existing == null) {
        target.set(field, value.deepCopy());
      } else if (!existing.equals(value)) {
        throw new IllegalStateException(
            "Conflicting path item field '" + field + "' for " + pathName);
      }
    }
  }

  private void mergeParameters(ObjectNode target, ArrayNode source, String pathName) {
    JsonNode existingNode = target.get("parameters");
    if (existingNode == null) {
      target.set("parameters", source.deepCopy());
      return;
    }
    if (!existingNode.isArray()) {
      throw new IllegalStateException("Path parameters must be an array for " + pathName);
    }
    ArrayNode parameters = (ArrayNode) existingNode;
    Set<String> keys = parameterKeys(parameters, pathName);
    for (JsonNode parameter : source) {
      String key = parameterKey(parameter, pathName);
      if (keys.add(key)) {
        parameters.add(parameter.deepCopy());
      }
    }
  }

  private Set<String> parameterKeys(ArrayNode parameters, String pathName) {
    Set<String> keys = new LinkedHashSet<>();
    for (JsonNode parameter : parameters) {
      keys.add(parameterKey(parameter, pathName));
    }
    return keys;
  }

  private String parameterKey(JsonNode parameter, String pathName) {
    JsonNode name = parameter.get("name");
    JsonNode location = parameter.get("in");
    if (name == null || !name.isTextual() || location == null || !location.isTextual()) {
      throw new IllegalStateException("Parameter without name/in for " + pathName);
    }
    return location.asText() + ":" + name.asText();
  }

  private boolean operationsEqual(JsonNode existing, JsonNode candidate) {
    ObjectNode left = (ObjectNode) existing.deepCopy();
    ObjectNode right = (ObjectNode) candidate.deepCopy();
    left.remove("operationId");
    right.remove("operationId");
    return left.equals(right);
  }

  private void ensureUniqueOperationId(
      ObjectNode operation, Set<String> reservedOperationIds, Set<String> operationIds) {
    JsonNode operationIdNode = operation.get("operationId");
    if (operationIdNode == null || !operationIdNode.isTextual()) {
      return;
    }
    String base = operationIdNode.asText();
    if (operationIds.add(base)) {
      return;
    }
    int suffix = 2;
    String candidate;
    do {
      candidate = base + "_" + suffix;
      suffix++;
    } while (reservedOperationIds.contains(candidate) || !operationIds.add(candidate));
    operation.put("operationId", candidate);
  }

  private Map<String, ObjectNode> mergeSchemas(
      List<InputDocument> documents, Map<String, ObjectNode> paths) {
    ObjectNode pathObject = mapper.createObjectNode();
    paths.forEach(pathObject::set);

    Deque<String> pending = new ArrayDeque<>(collectReferences(pathObject));
    Map<String, ObjectNode> schemas = new TreeMap<>();
    while (!pending.isEmpty()) {
      String name = pending.removeFirst();
      if (schemas.containsKey(name)) {
        continue;
      }
      ObjectNode merged = null;
      for (InputDocument document : documents) {
        JsonNode schema = document.root().path("components").path("schemas").get(name);
        if (schema == null) {
          continue;
        }
        if (!schema.isObject()) {
          throw new IllegalStateException("Schema is not an object: " + name);
        }
        if (merged == null) {
          merged = (ObjectNode) schema.deepCopy();
        } else {
          mergeCompatible(merged, (ObjectNode) schema, name);
        }
      }
      if (merged == null) {
        throw new IllegalStateException("Unresolved schema reference: " + name);
      }
      schemas.put(name, merged);
      pending.addAll(collectReferences(merged));
    }
    return schemas;
  }

  private Map<String, ObjectNode> mergeSecuritySchemes(List<InputDocument> documents) {
    Map<String, ObjectNode> merged = new TreeMap<>();
    for (InputDocument document : documents) {
      JsonNode schemes = document.root().path("components").path("securitySchemes");
      if (!schemes.isObject()) {
        continue;
      }
      for (Map.Entry<String, JsonNode> entry : schemes.properties()) {
        if (!entry.getValue().isObject()) {
          throw new IllegalStateException("Security scheme is not an object: " + entry.getKey());
        }
        ObjectNode existing = merged.get(entry.getKey());
        if (existing == null) {
          merged.put(entry.getKey(), (ObjectNode) entry.getValue().deepCopy());
        } else if (!existing.equals(entry.getValue())) {
          throw new IllegalStateException("Conflicting security scheme: " + entry.getKey());
        }
      }
    }
    return merged;
  }

  private Set<String> collectReferences(JsonNode node) {
    Set<String> references = new TreeSet<>();
    collectReferences(node, references);
    return references;
  }

  private void collectReferences(JsonNode node, Set<String> references) {
    if (node.isObject()) {
      JsonNode reference = node.get("$ref");
      if (reference != null
          && reference.isTextual()
          && reference.asText().startsWith(SCHEMA_REF_PREFIX)) {
        references.add(reference.asText().substring(SCHEMA_REF_PREFIX.length()));
      }
      for (Map.Entry<String, JsonNode> entry : node.properties()) {
        collectReferences(entry.getValue(), references);
      }
    } else if (node.isArray()) {
      for (JsonNode child : node) {
        collectReferences(child, references);
      }
    }
  }

  private void mergeCompatible(ObjectNode target, ObjectNode source, String pointer) {
    for (Map.Entry<String, JsonNode> entry : source.properties()) {
      String field = entry.getKey();
      JsonNode sourceValue = entry.getValue();
      JsonNode targetValue = target.get(field);
      if (targetValue == null) {
        target.set(field, sourceValue.deepCopy());
        continue;
      }
      if (targetValue.equals(sourceValue)) {
        continue;
      }
      if (targetValue.isObject() && sourceValue.isObject()) {
        mergeCompatible((ObjectNode) targetValue, (ObjectNode) sourceValue, pointer + "/" + field);
        continue;
      }
      if (targetValue.isArray() && sourceValue.isArray()) {
        mergeArray(target, field, (ArrayNode) targetValue, (ArrayNode) sourceValue, pointer);
        continue;
      }
      if (targetValue.isObject() && targetValue.isEmpty()) {
        target.set(field, sourceValue.deepCopy());
        continue;
      }
      if (sourceValue.isObject() && sourceValue.isEmpty()) {
        continue;
      }
      throw new IllegalStateException("Conflicting schema definition at " + pointer + "/" + field);
    }
  }

  private void mergeArray(
      ObjectNode target,
      String field,
      ArrayNode targetValue,
      ArrayNode sourceValue,
      String pointer) {
    if (targetValue.isEmpty()) {
      target.set(field, sourceValue.deepCopy());
      return;
    }
    if (sourceValue.isEmpty() || targetValue.equals(sourceValue)) {
      return;
    }
    throw new IllegalStateException("Conflicting schema array at " + pointer + "/" + field);
  }

  private Map<String, ObjectNode> collectTags(
      List<InputDocument> documents, Map<String, ObjectNode> paths) {
    Map<String, ObjectNode> tags = new TreeMap<>();
    for (InputDocument document : documents) {
      JsonNode tagNodes = document.root().get("tags");
      if (tagNodes == null || !tagNodes.isArray()) {
        continue;
      }
      for (JsonNode tagNode : tagNodes) {
        if (tagNode.isObject() && tagNode.hasNonNull("name")) {
          addTag(tags, (ObjectNode) tagNode);
        }
      }
    }
    for (ObjectNode pathItem : paths.values()) {
      for (String method : HTTP_METHODS) {
        JsonNode operation = pathItem.get(method);
        if (operation == null || !operation.isObject()) {
          continue;
        }
        JsonNode operationTags = operation.get("tags");
        if (operationTags == null || !operationTags.isArray()) {
          continue;
        }
        for (JsonNode tag : operationTags) {
          if (tag.isTextual()) {
            ObjectNode tagObject = mapper.createObjectNode();
            tagObject.put("name", tag.asText());
            addTag(tags, tagObject);
          }
        }
      }
    }
    return tags;
  }

  private void addTag(Map<String, ObjectNode> tags, ObjectNode tag) {
    String name = tag.get("name").asText();
    ObjectNode existing = tags.get(name);
    if (existing == null) {
      tags.put(name, tag.deepCopy());
      return;
    }
    String existingDescription = existing.path("description").asText("");
    String description = tag.path("description").asText("");
    if (description.length() > existingDescription.length()) {
      existing.put("description", description);
    }
  }

  private boolean isApiPath(String path, String apiPrefix) {
    return path.startsWith(apiPrefix + "/") && !path.startsWith(apiPrefix + apiPrefix + "/");
  }

  private record InputDocument(String label, ObjectNode root) {

    String schemaPrefix() {
      String sanitized = label.replaceAll("[^A-Za-z0-9]", "");
      if (sanitized.isEmpty()) {
        return "";
      }
      return Character.toUpperCase(sanitized.charAt(0)) + sanitized.substring(1);
    }
  }
}
