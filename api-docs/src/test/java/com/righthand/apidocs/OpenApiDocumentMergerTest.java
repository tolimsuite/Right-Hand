package com.righthand.apidocs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenApiDocumentMergerTest {

  private static final String VERSION = "1.2.3";
  private static final String PREFIX = "/apis/right-hand.tolim.cn/" + VERSION;

  private final JsonMapper mapper = JsonMapper.builder().build();
  private final OpenApiDocumentMerger merger = new OpenApiDocumentMerger(mapper);

  @TempDir Path temporaryDirectory;

  @Test
  void keepsOnlyPrefixedPathsAndMakesOperationIdsUnique() throws IOException {
    Path management =
        write(
            "management.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/users": {
                  "get": {"operationId": "list", "responses": {"200": {"description": "OK"}}}
                },
                "/internal": {
                  "get": {"operationId": "internal", "responses": {"200": {"description": "OK"}}}
                },
                "/apis/right-hand.tolim.cn/1.2.3/apis/right-hand.tolim.cn/1.2.3/repeated": {
                  "get": {"operationId": "repeated", "responses": {"200": {"description": "OK"}}}
                }
              }
            }
            """);
    Path oauth =
        write(
            "oauth.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/users": {
                  "get": {"operationId": "list", "responses": {"200": {"description": "OK"}}}
                },
                "/apis/right-hand.tolim.cn/1.2.3/tokens": {
                  "post": {"operationId": "issue", "responses": {"200": {"description": "OK"}}}
                }
              }
            }
            """);

    Path output = temporaryDirectory.resolve("openapi.json");
    merger.merge(output, List.of(management, oauth), PREFIX, VERSION);

    JsonNode document = mapper.readTree(Files.readString(output));
    List<String> pathNames =
        document.path("paths").properties().stream().map(Map.Entry::getKey).toList();
    assertThat(pathNames).containsExactly(PREFIX + "/tokens", PREFIX + "/users");
    assertThat(
            document
                .path("paths")
                .path(PREFIX + "/users")
                .path("get")
                .path("operationId")
                .asText())
        .isEqualTo("list");
    assertThat(
            document
                .path("paths")
                .path(PREFIX + "/tokens")
                .path("post")
                .path("operationId")
                .asText())
        .isEqualTo("issue");
  }

  @Test
  void mergesCompatibleSchemaDefinitions() throws IOException {
    Path management =
        write(
            "management.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/users": {
                  "get": {
                    "operationId": "list",
                    "responses": {
                      "200": {
                        "description": "OK",
                        "content": {
                          "application/json": {
                            "schema": {"$ref": "#/components/schemas/Result"}
                          }
                        }
                      }
                    }
                  }
                }
              },
              "components": {
                "schemas": {
                  "Result": {"type": "object", "properties": {"data": {}}}
                }
              }
            }
            """);
    Path oauth =
        write(
            "oauth.json",
            """
            {
              "openapi": "3.0.1",
              "components": {
                "schemas": {
                  "Result": {"type": "object", "properties": {"data": {"type": "object"}}}
                }
              }
            }
            """);

    Path output = temporaryDirectory.resolve("openapi.json");
    merger.merge(output, List.of(management, oauth), PREFIX, VERSION);

    JsonNode document = mapper.readTree(Files.readString(output));
    assertThat(
            document
                .path("components")
                .path("schemas")
                .path("Result")
                .path("properties")
                .path("data")
                .path("type")
                .asText())
        .isEqualTo("object");
  }

  @Test
  void keepsTheFirstDefinitionWhenAnOperationConflicts() throws IOException {
    Path management =
        write(
            "management.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/users": {
                  "get": {"operationId": "list", "summary": "Management", "responses": {}}
                }
              }
            }
            """);
    Path oauth =
        write(
            "oauth.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/users": {
                  "get": {"operationId": "list", "summary": "OAuth", "responses": {}}
                }
              }
            }
            """);

    Path output = temporaryDirectory.resolve("openapi.json");
    merger.merge(output, List.of(management, oauth), PREFIX, VERSION);

    JsonNode document = mapper.readTree(Files.readString(output));
    assertThat(
            document
                .path("paths")
                .path(PREFIX + "/users")
                .path("get")
                .path("summary")
                .asText())
        .isEqualTo("Management");
  }

  @Test
  void renamesConflictingSchemasFromLaterDocuments() throws IOException {
    Path management =
        write(
            "management.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/management-result": {
                  "get": {
                    "operationId": "managementResult",
                    "responses": {
                      "200": {
                        "description": "OK",
                        "content": {
                          "application/json": {
                            "schema": {"$ref": "#/components/schemas/Result"}
                          }
                        }
                      }
                    }
                  }
                }
              },
              "components": {
                "schemas": {
                  "Result": {"type": "object", "properties": {"name": {"type": "string"}}}
                }
              }
            }
            """);
    Path oauth =
        write(
            "oauth.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/result": {
                  "get": {
                    "operationId": "result",
                    "responses": {
                      "200": {
                        "description": "OK",
                        "content": {
                          "application/json": {
                            "schema": {"$ref": "#/components/schemas/Result"}
                          }
                        }
                      }
                    }
                  }
                }
              },
              "components": {
                "schemas": {
                  "Result": {"type": "object", "properties": {"code": {"type": "integer"}}}
                }
              }
            }
            """);

    Path output = temporaryDirectory.resolve("openapi.json");
    merger.merge(output, List.of(management, oauth), PREFIX, VERSION);

    JsonNode document = mapper.readTree(Files.readString(output));
    List<String> schemaNames =
        document.path("components").path("schemas").properties().stream()
            .map(Map.Entry::getKey)
            .toList();
    assertThat(schemaNames).contains("Result", "OauthResult");
    assertThat(
            document
                .path("paths")
                .path(PREFIX + "/result")
                .path("get")
                .path("responses")
                .path("200")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asText())
        .isEqualTo("#/components/schemas/OauthResult");
  }

  @Test
  void writesTheDocumentDeterministically() throws IOException {
    Path management =
        write(
            "management.json",
            """
            {
              "openapi": "3.0.1",
              "paths": {
                "/apis/right-hand.tolim.cn/1.2.3/zeta": {
                  "get": {"operationId": "zeta", "responses": {"200": {"description": "OK"}}}
                },
                "/apis/right-hand.tolim.cn/1.2.3/alpha": {
                  "get": {"operationId": "alpha", "responses": {"200": {"description": "OK"}}}
                }
              }
            }
            """);
    Path oauth = write("oauth.json", """
            {"openapi": "3.0.1", "paths": {}}
            """);

    Path first = temporaryDirectory.resolve("first.json");
    Path second = temporaryDirectory.resolve("second.json");
    merger.merge(first, List.of(management, oauth), PREFIX, VERSION);
    merger.merge(second, List.of(management, oauth), PREFIX, VERSION);

    assertThat(Files.readString(first)).isEqualTo(Files.readString(second));
    assertThat(Files.readString(first)).endsWith("\n");
  }

  @Test
  void declaresADeploymentRelativeServer() throws IOException {
    Path fragment =
        write(
            "fragment.json",
            """
            {"openapi": "3.0.1", "paths": {}}
            """);

    Path output = temporaryDirectory.resolve("openapi.json");
    merger.merge(output, List.of(fragment), PREFIX, VERSION);

    JsonNode document = mapper.readTree(Files.readString(output));
    assertThat(document.path("servers").size()).isEqualTo(1);
    assertThat(document.path("servers").get(0).path("url").asText()).isEqualTo("/");
  }

  private Path write(String name, String content) throws IOException {
    Path file = temporaryDirectory.resolve(name);
    Files.writeString(file, content);
    return file;
  }
}
